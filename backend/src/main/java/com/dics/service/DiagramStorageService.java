package com.dics.service;

import com.dics.common.ApiException;
import com.dics.dto.DiagramDtos;
import com.dics.entity.Diagram;
import com.dics.entity.DiagramAccess;
import com.dics.entity.EffectiveRole;
import com.dics.registry.DiagramTypeRegistry;
import com.dics.repository.DiagramAccessRepository;
import com.dics.repository.DiagramRepository;
import com.dics.repository.DiagramSessionRepository;
import com.dics.repository.DiagramVersionRepository;
import com.dics.repository.SessionParticipantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Diagram storage (M2): create/load/search/rename/save/import/export/settings/delete.
 * Permissions are re-checked server-side on every operation (BR-04/19).
 * Saving {@code content} here is the AutoSave persistence path (BR-17): it updates
 * only {@code Diagram.content} and NEVER creates a {@link com.dics.entity.DiagramVersion}.
 */
@Service
public class DiagramStorageService {

    private final DiagramRepository diagramRepository;
    private final DiagramAccessRepository diagramAccessRepository;
    private final DiagramVersionRepository diagramVersionRepository;
    private final DiagramSessionRepository diagramSessionRepository;
    private final SessionParticipantRepository sessionParticipantRepository;
    private final PermissionChecker permissionChecker;
    private final DiagramTypeRegistry diagramTypeRegistry;
    private final LiveDocumentStore liveDocumentStore;
    private final FlushScheduler flushScheduler;
    private final SessionGraceSweeper sessionGraceSweeper;
    private final MembershipCache membershipCache;

    public DiagramStorageService(DiagramRepository diagramRepository,
                                 DiagramAccessRepository diagramAccessRepository,
                                 DiagramVersionRepository diagramVersionRepository,
                                 DiagramSessionRepository diagramSessionRepository,
                                 SessionParticipantRepository sessionParticipantRepository,
                                 PermissionChecker permissionChecker,
                                 DiagramTypeRegistry diagramTypeRegistry,
                                 LiveDocumentStore liveDocumentStore,
                                 FlushScheduler flushScheduler,
                                 SessionGraceSweeper sessionGraceSweeper,
                                 MembershipCache membershipCache) {
        this.diagramRepository = diagramRepository;
        this.diagramAccessRepository = diagramAccessRepository;
        this.diagramVersionRepository = diagramVersionRepository;
        this.diagramSessionRepository = diagramSessionRepository;
        this.sessionParticipantRepository = sessionParticipantRepository;
        this.permissionChecker = permissionChecker;
        this.diagramTypeRegistry = diagramTypeRegistry;
        this.liveDocumentStore = liveDocumentStore;
        this.flushScheduler = flushScheduler;
        this.sessionGraceSweeper = sessionGraceSweeper;
        this.membershipCache = membershipCache;
    }

    @Transactional
    public DiagramDtos.DiagramDetailDto createDiagram(String userId, DiagramDtos.CreateDiagramRequest req) {
        permissionChecker.assertAuthenticated(userId);
        diagramTypeRegistry.getType(req.diagramType()); // 400 on unknown type (NFR-08 registry gate)
        Diagram diagram = new Diagram(userId, req.name(), req.description(), req.diagramType(),
                DiagramContentHelper.createEmptyContent(req.diagramType())); // creator becomes Owner, BR-01
        diagramRepository.save(diagram);
        return DiagramDtos.DiagramDetailDto.from(diagram, EffectiveRole.OWNER);
    }

    /** DEC-05: only owned + granted diagrams are discoverable (no public access in v1). */
    @Transactional(readOnly = true)
    public List<DiagramDtos.DiagramSummaryDto> listAccessible(String userId, String search) {
        permissionChecker.assertAuthenticated(userId);
        Map<String, Diagram> byId = new LinkedHashMap<>();
        for (Diagram d : diagramRepository.findByOwnerId(userId)) {
            byId.put(d.getId(), d);
        }
        List<String> grantedIds = diagramAccessRepository.findByUserId(userId).stream()
                .map(DiagramAccess::getDiagramId).distinct().toList();
        if (!grantedIds.isEmpty()) {
            for (Diagram d : diagramRepository.findByIdIn(grantedIds)) {
                byId.putIfAbsent(d.getId(), d);
            }
        }
        String needle = search != null ? search.trim().toLowerCase() : "";
        List<DiagramDtos.DiagramSummaryDto> result = new ArrayList<>();
        for (Diagram d : byId.values()) {
            if (!needle.isEmpty() && (d.getName() == null || !d.getName().toLowerCase().contains(needle))) {
                continue;
            }
            EffectiveRole role = permissionChecker.resolveEffectiveRole(userId, d).orElse(null);
            result.add(DiagramDtos.DiagramSummaryDto.from(d, role));
        }
        result.sort((a, b) -> {
            InstantCmp cmp = new InstantCmp();
            return cmp.compare(b.updatedAt(), a.updatedAt());
        });
        return result;
    }

    private static final class InstantCmp {
        int compare(java.time.Instant a, java.time.Instant b) {
            if (a == b) return 0;
            if (a == null) return -1;
            if (b == null) return 1;
            return a.compareTo(b);
        }
    }

    @Transactional(readOnly = true)
    public DiagramDtos.DiagramDetailDto getDiagram(String userId, String diagramId) {
        Diagram diagram = requireDiagram(diagramId);
        permissionChecker.assertCanView(userId, diagram);
        return toDetail(userId, diagram);
    }

    @Transactional
    public DiagramDtos.DiagramDetailDto renameDiagram(String userId, String diagramId,
                                                      DiagramDtos.UpdateDiagramRequest req) {
        Diagram diagram = requireDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);
        if (req.name() != null && !req.name().isBlank()) {
            diagram.setName(req.name());
        }
        if (req.description() != null) {
            diagram.setDescription(req.description());
        }
        diagram.touch();
        diagramRepository.save(diagram);
        return toDetail(userId, diagram);
    }

    /**
     * Whole-document checkpoint (master §7.4, BR-24): FORBIDDEN while a session is
     * ACTIVE (the RAM LiveDocument is the truth; sidecar/Yjs ops own writes then).
     * When allowed (cold path), it MUST carry expectedVersion + expectedServerSeq;
     * any mismatch -> 409 so a stale whole-doc writer can never clobber newer state.
     * Delegates to {@link FlushScheduler} so there is still exactly one DB writer.
     */
    @Transactional
    public DiagramDtos.DiagramDetailDto saveContent(String userId, String diagramId, String content) {
        return saveContentChecked(userId, diagramId, content, null, null);
    }

    @Transactional
    public DiagramDtos.DiagramDetailDto saveContentChecked(String userId, String diagramId, String content,
                                                           Long expectedVersion, Long expectedServerSeq) {
        Diagram diagram = requireDiagram(diagramId);
        permissionChecker.assertCanEdit(userId, diagram); // Viewer rejected server-side, BR-08/09/19
        DiagramContentHelper.parseContent(content);
        diagramTypeRegistry.requireValidContent(diagram.getDiagramType(), content);

        boolean sessionActive = diagramSessionRepository
                .findByDiagramIdAndStatus(diagramId, com.dics.entity.SessionStatus.ACTIVE).isPresent();
        if (sessionActive) {
            throw ApiException.conflict("Whole-document save is not allowed while a collaboration session is ACTIVE;"
                    + " edits must go through the realtime ops path");
        }
        if (expectedVersion == null || expectedServerSeq == null) {
            throw ApiException.conflict("Whole-document save requires expectedVersion and expectedServerSeq");
        }
        Long currentVersion = diagram.getObjectVersion() != null ? diagram.getObjectVersion() : 0L;
        if (!expectedVersion.equals(currentVersion) || expectedServerSeq != diagram.getServerSeq()) {
            throw ApiException.conflict("Stale whole-document save: expectedVersion/expectedServerSeq do not match"
                    + " the current diagram state (reload and retry)");
        }

        // Apply through the RAM mirror + FlushScheduler (single writer), then return flushed state.
        LiveDocument doc = liveDocumentStore.loadOrCreate(diagramId);
        long nextSeq = doc.getServerSeq() + 1;
        doc.applyAccepted(content, nextSeq, userId);
        boolean flushed = flushScheduler.flushDiagram(diagramId);
        if (!flushed) {
            throw ApiException.conflict("Diagram content is being updated concurrently; reload and retry");
        }
        Diagram refreshed = requireDiagram(diagramId);
        return toDetail(userId, refreshed);
    }

    @Transactional
    public DiagramDtos.DiagramDetailDto importDiagram(String userId, DiagramDtos.ImportDiagramRequest req) {
        permissionChecker.assertAuthenticated(userId);
        diagramTypeRegistry.getType(req.diagramType());
        DiagramContentHelper.parseContent(req.content());
        diagramTypeRegistry.requireValidContent(req.diagramType(), req.content());
        Diagram diagram = new Diagram(userId, req.name(), req.description(), req.diagramType(), req.content());
        diagramRepository.save(diagram);
        return DiagramDtos.DiagramDetailDto.from(diagram, EffectiveRole.OWNER);
    }

    /** DEC-08: Export is Editor+ (Viewer blocked server-side even if UI hides it). */
    @Transactional(readOnly = true)
    public DiagramDtos.ExportDto exportDiagram(String userId, String diagramId) {
        Diagram diagram = requireDiagram(diagramId);
        permissionChecker.assertCanEdit(userId, diagram);
        return DiagramDtos.ExportDto.from(diagram);
    }

    /** UC-21/DEC-03 policy flags live on Diagram; only Owner may change them. */
    @Transactional
    public DiagramDtos.DiagramDetailDto updateSettings(String userId, String diagramId,
                                                      DiagramDtos.SettingsRequest req) {
        Diagram diagram = requireDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);
        if (req.allowEditorSnapshot() != null) {
            diagram.setAllowEditorSnapshot(req.allowEditorSnapshot());
        }
        if (req.allowEditorRestore() != null) {
            diagram.setAllowEditorRestore(req.allowEditorRestore());
        }
        diagram.touch();
        diagramRepository.save(diagram);
        return toDetail(userId, diagram);
    }

    /** UC-20 Owner-only delete; children belong to exactly one Diagram (ERD cascade). */
    @Transactional
    public void deleteDiagram(String userId, String diagramId) {
        Diagram diagram = requireDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);
        // Final-flush any live session + evict RAM mirror before rows disappear.
        sessionGraceSweeper.forceFinalize(diagramId);
        liveDocumentStore.evict(diagramId);
        membershipCache.evictDiagram(diagramId);
        diagramVersionRepository.deleteByDiagramId(diagramId);
        for (var session : diagramSessionRepository.findByDiagramIdOrderByStartedAtDesc(diagramId)) {
            sessionParticipantRepository.deleteBySessionId(session.getId());
        }
        diagramSessionRepository.deleteByDiagramId(diagramId);
        diagramAccessRepository.deleteByDiagramId(diagramId);
        diagramRepository.delete(diagram);
    }

    public Diagram requireDiagram(String diagramId) {
        return diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
    }

    private DiagramDtos.DiagramDetailDto toDetail(String userId, Diagram diagram) {
        EffectiveRole role = permissionChecker.resolveEffectiveRole(userId, diagram).orElse(null);
        return DiagramDtos.DiagramDetailDto.from(diagram, role);
    }
}
