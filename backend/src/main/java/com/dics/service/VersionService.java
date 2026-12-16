package com.dics.service;

import com.dics.common.ApiException;
import com.dics.dto.VersionDtos;
import com.dics.entity.Diagram;
import com.dics.entity.DiagramVersion;
import com.dics.entity.SessionStatus;
import com.dics.entity.User;
import com.dics.entity.VersionSource;
import com.dics.repository.DiagramRepository;
import com.dics.repository.DiagramSessionRepository;
import com.dics.repository.DiagramVersionRepository;
import com.dics.repository.UserRepository;
import com.dics.websocket.WsMessages;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Version management (master v1.2 §5.4/§7.8, DEC-07, STD-05).
 * MANUAL/policy snapshots carry source/sessionId/serverSeq. Restore INSERTs a
 * brand-new version (source=RESTORE), applies content through the per-diagram
 * lock + serverSeq + FlushScheduler (never a direct DB write racing live ops),
 * and broadcasts STATE_RESTORED after the RAM commit. History is never rewritten.
 * When a session is ACTIVE, snapshots read the RAM LiveDocument, not stale DB content.
 */
@Service
public class VersionService {

    private final DiagramRepository diagramRepository;
    private final DiagramVersionRepository diagramVersionRepository;
    private final DiagramSessionRepository diagramSessionRepository;
    private final UserRepository userRepository;
    private final PermissionChecker permissionChecker;
    private final SimpMessagingTemplate messagingTemplate;
    private final LiveDocumentStore liveDocumentStore;
    private final SequenceService sequenceService;
    private final FlushScheduler flushScheduler;

    public VersionService(DiagramRepository diagramRepository,
                          DiagramVersionRepository diagramVersionRepository,
                          DiagramSessionRepository diagramSessionRepository,
                          UserRepository userRepository,
                          PermissionChecker permissionChecker,
                          SimpMessagingTemplate messagingTemplate,
                          LiveDocumentStore liveDocumentStore,
                          SequenceService sequenceService,
                          FlushScheduler flushScheduler) {
        this.diagramRepository = diagramRepository;
        this.diagramVersionRepository = diagramVersionRepository;
        this.diagramSessionRepository = diagramSessionRepository;
        this.userRepository = userRepository;
        this.permissionChecker = permissionChecker;
        this.messagingTemplate = messagingTemplate;
        this.liveDocumentStore = liveDocumentStore;
        this.sequenceService = sequenceService;
        this.flushScheduler = flushScheduler;
    }

    /** UC-17 manual snapshot; Editor allowed only when the Diagram policy flag permits (DEC-03). */
    @Transactional
    public VersionDtos.VersionSummaryDto createSnapshot(String userId, String diagramId, String description) {
        Diagram diagram = requireDiagram(diagramId);
        permissionChecker.assertCanSnapshot(userId, diagram);
        String desc = description != null && !description.isBlank() ? description : "Manual snapshot";
        SnapshotData data = currentContentAndSeq(diagramId, diagram);
        return toSummary(createVersionRecord(diagram, userId, desc, data.content(),
                VersionSource.MANUAL, data.sessionId(), data.serverSeq()));
    }

    /** DEC-07 policy path (timer/milestone): system-triggered, no interactive user permission. */
    @Transactional
    public VersionDtos.VersionSummaryDto createPolicySnapshot(String diagramId, String createdBy, String description) {
        Diagram diagram = requireDiagram(diagramId);
        String desc = description != null && !description.isBlank() ? description : "Policy snapshot";
        SnapshotData data = currentContentAndSeq(diagramId, diagram);
        String creator = createdBy != null && !createdBy.isBlank() ? createdBy : diagram.getOwnerId();
        return toSummary(createVersionRecord(diagram, creator, desc, data.content(),
                VersionSource.MANUAL, data.sessionId(), data.serverSeq()));
    }

    @Transactional(readOnly = true)
    public List<VersionDtos.VersionSummaryDto> listVersions(String userId, String diagramId) {
        Diagram diagram = requireDiagram(diagramId);
        permissionChecker.assertCanViewVersions(userId, diagram); // DEC-02: Editor+ only
        return diagramVersionRepository.findByDiagramIdOrderByVersionNumberDesc(diagramId).stream()
                .map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public VersionDtos.VersionDetailDto getVersion(String userId, String diagramId, String versionId) {
        Diagram diagram = requireDiagram(diagramId);
        permissionChecker.assertCanViewVersions(userId, diagram);
        DiagramVersion version = requireVersion(diagramId, versionId);
        return VersionDtos.VersionDetailDto.from(version, creatorName(version));
    }

    /** UC-24 compare (Editor+). Diff is keyed by object id within the Content Schema. */
    @Transactional(readOnly = true)
    public VersionDtos.CompareResponse compareVersions(String userId, String diagramId, String fromId, String toId) {
        Diagram diagram = requireDiagram(diagramId);
        permissionChecker.assertCanViewVersions(userId, diagram);
        DiagramVersion from = requireVersion(diagramId, fromId);
        DiagramVersion to = requireVersion(diagramId, toId);

        Map<String, JsonNode> fromObjects = indexById(from.getSnapshot());
        Map<String, JsonNode> toObjects = indexById(to.getSnapshot());

        List<String> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        List<VersionDtos.ChangedObject> changed = new ArrayList<>();

        for (String id : toObjects.keySet()) {
            if (!fromObjects.containsKey(id)) {
                added.add(id);
            }
        }
        for (Map.Entry<String, JsonNode> e : fromObjects.entrySet()) {
            JsonNode after = toObjects.get(e.getKey());
            if (after == null) {
                removed.add(e.getKey());
            } else if (!e.getValue().equals(after)) {
                changed.add(new VersionDtos.ChangedObject(e.getKey(), e.getValue(), after,
                        changedFields(e.getValue(), after)));
            }
        }

        JsonNode fromRoot = DiagramContentHelper.parseContent(from.getSnapshot());
        JsonNode toRoot = DiagramContentHelper.parseContent(to.getSnapshot());
        boolean sameSchema = fromRoot.path("schemaVersion").asInt(1) == toRoot.path("schemaVersion").asInt(1);

        return new VersionDtos.CompareResponse(toSummary(from), toSummary(to), added, removed, changed, sameSchema);
    }

    /**
     * UC-25 restore (Owner by default; Editor only when allowEditorRestore, DEC-03).
     * Creates a NEW version (source=RESTORE), moves content through the lock/seq/flush
     * path, preserves every historical row, and broadcasts STATE_RESTORED.
     */
    @Transactional
    public VersionDtos.VersionSummaryDto restoreAsNewVersion(String userId, String diagramId, String versionId) {
        Diagram diagram = requireDiagram(diagramId);
        permissionChecker.assertCanRestore(userId, diagram);
        DiagramVersion target = requireVersion(diagramId, versionId);
        String restoredContent = target.getSnapshot();

        // Seal the restore version first (DB row), then apply content through the realtime path.
        SnapshotData before = currentContentAndSeq(diagramId, diagram);
        DiagramVersion created = createVersionRecord(diagram, userId,
                "Restored from version " + target.getVersionNumber(), restoredContent,
                VersionSource.RESTORE, before.sessionId(), before.serverSeq());

        liveDocumentStore.withLock(diagramId, () -> {
            LiveDocument doc = liveDocumentStore.loadOrCreate(diagramId);
            WsMessages.OperationMessage restoreOp = new WsMessages.OperationMessage(
                    UUID.randomUUID().toString(), "system", "RESTORE_STATE", null, null,
                    null, null, userId, null, null);
            long seq = sequenceService.assignNext(doc, restoreOp);
            doc.applyAccepted(restoredContent, seq, userId);
            // RAM commit point: broadcast before lock release, flush is debounced by FlushScheduler.
            Map<String, Object> message = new LinkedHashMap<>();
            message.put("type", "STATE_RESTORED");
            message.put("content", restoredContent);
            message.put("newVersionNumber", created.getVersionNumber());
            message.put("restoredFromVersionNumber", target.getVersionNumber());
            message.put("serverSeq", seq);
            messagingTemplate.convertAndSend("/topic/diagrams/" + diagramId + "/system", message);
            WsMessages.OperationMessage enriched = new WsMessages.OperationMessage(
                    restoreOp.opId(), restoreOp.clientId(), restoreOp.type(), null, null,
                    null, null, userId, null, seq);
            messagingTemplate.convertAndSend("/topic/diagrams/" + diagramId + "/ops", enriched);
            return null;
        });
        // DB write is owned solely by FlushScheduler (BR-20): mark dirty here and
        // let the debounced scan persist. Flushing synchronously inside this
        // @Transactional request would join the committing transaction and fail.
        flushScheduler.scheduleFlush(diagramId);
        return toSummary(created);
    }

    // ------------------------------------------------------------------ internals

    private record SnapshotData(String content, String sessionId, long serverSeq) {
    }

    /** Content truth: RAM LiveDocument while ACTIVE, else DB content. Runs inside the diagram lock. */
    private SnapshotData currentContentAndSeq(String diagramId, Diagram diagram) {
        return liveDocumentStore.withLock(diagramId, () -> {
            var active = diagramSessionRepository.findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE);
            if (active.isPresent()) {
                LiveDocument doc = liveDocumentStore.loadOrCreate(diagramId);
                return new SnapshotData(doc.getContentJson(), active.get().getId(), doc.getServerSeq());
            }
            return new SnapshotData(diagram.getContent(), null, diagram.getServerSeq());
        });
    }

    private DiagramVersion createVersionRecord(Diagram diagram, String createdBy, String description,
                                               String snapshot, VersionSource source,
                                               String sessionId, long serverSeq) {
        int next = diagramVersionRepository.findMaxVersionNumber(diagram.getId()).orElse(0) + 1;
        DiagramVersion version = new DiagramVersion(diagram.getId(), next, snapshot, createdBy, description);
        version.setSource(source);
        version.setSessionId(sessionId);
        version.setServerSeq(serverSeq);
        DiagramVersion saved = diagramVersionRepository.save(version);
        diagram.setCurrentVersionId(saved.getId());
        diagram.touch();
        diagramRepository.save(diagram);
        return saved;
    }

    private Map<String, JsonNode> indexById(String contentJson) {
        Map<String, JsonNode> byId = new LinkedHashMap<>();
        if (contentJson == null) {
            return byId;
        }
        JsonNode root = DiagramContentHelper.parseContent(contentJson);
        Iterator<JsonNode> it = DiagramContentHelper.requireObjectsArray(root).elements();
        while (it.hasNext()) {
            JsonNode node = it.next();
            String id = node.path("id").asText(null);
            if (id != null && !id.isBlank()) {
                byId.put(id, node);
            }
        }
        return byId;
    }

    private List<String> changedFields(JsonNode before, JsonNode after) {
        Set<String> fields = new HashSet<>();
        Iterator<String> b = before.fieldNames();
        while (b.hasNext()) fields.add(b.next());
        Iterator<String> a = after.fieldNames();
        while (a.hasNext()) fields.add(a.next());
        List<String> diff = new ArrayList<>();
        for (String field : fields) {
            JsonNode bv = before.get(field);
            JsonNode av = after.get(field);
            if (bv == null || av == null || !bv.equals(av)) {
                diff.add(field);
            }
        }
        diff.sort(String::compareTo);
        return diff;
    }

    private DiagramVersion requireVersion(String diagramId, String versionId) {
        return diagramVersionRepository.findByIdAndDiagramId(versionId, diagramId)
                .orElseThrow(() -> ApiException.notFound("Version not found: " + versionId));
    }

    private Diagram requireDiagram(String diagramId) {
        return diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
    }

    private VersionDtos.VersionSummaryDto toSummary(DiagramVersion v) {
        return VersionDtos.VersionSummaryDto.from(v, creatorName(v));
    }

    private String creatorName(DiagramVersion v) {
        if (v.getCreatedBy() == null) {
            return "";
        }
        return userRepository.findById(v.getCreatedBy()).map(User::getFullName).orElse("");
    }
}
