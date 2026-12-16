package com.dics.dto;

import com.dics.entity.Diagram;
import com.dics.entity.EffectiveRole;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public final class DiagramDtos {

    private DiagramDtos() {
    }

    public record CreateDiagramRequest(@NotBlank String name, String description,
                                       @NotBlank String diagramType) {
    }

    public record UpdateDiagramRequest(String name, String description) {
    }

    /**
     * Whole-document checkpoint (non-realtime path only, master §7.4): must carry the
     * client's expected @Version + serverSeq; mismatch -> 409. Banned while a session
     * is ACTIVE (the live RAM document is the truth then).
     */
    public record SaveContentRequest(@NotBlank String content, Long expectedVersion,
                                     Long expectedServerSeq) {
    }

    public record ImportDiagramRequest(@NotBlank String name, String description,
                                       @NotBlank String diagramType, @NotBlank String content) {
    }

    public record SettingsRequest(Boolean allowEditorSnapshot, Boolean allowEditorRestore) {
    }

    public record DiagramSummaryDto(
            String diagramId,
            String name,
            String description,
            String diagramType,
            String ownerId,
            String myRole,
            boolean allowEditorSnapshot,
            boolean allowEditorRestore,
            String currentVersionId,
            Instant createdAt,
            Instant updatedAt) {

        public static DiagramSummaryDto from(Diagram d, EffectiveRole role) {
            return from(d, role != null ? role.name() : null);
        }

        public static DiagramSummaryDto from(Diagram d, String myRole) {
            return new DiagramSummaryDto(
                    d.getId(), d.getName(), d.getDescription(), d.getDiagramType(), d.getOwnerId(), myRole,
                    d.isAllowEditorSnapshot(), d.isAllowEditorRestore(), d.getCurrentVersionId(),
                    d.getCreatedAt(), d.getUpdatedAt());
        }
    }

    public record DiagramDetailDto(
            String diagramId,
            String name,
            String description,
            String diagramType,
            String ownerId,
            String myRole,
            boolean allowEditorSnapshot,
            boolean allowEditorRestore,
            String currentVersionId,
            Instant createdAt,
            Instant updatedAt,
            String content,
            String shareToken,
            String sharePermission,
            Instant shareExpiresAt,
            boolean isOwner,
            long serverSeq,
            long lastFlushedSeq,
            Long objectVersion) {

        public static DiagramDetailDto from(Diagram d, EffectiveRole role) {
            boolean owner = role == EffectiveRole.OWNER;
            return new DiagramDetailDto(
                    d.getId(), d.getName(), d.getDescription(), d.getDiagramType(), d.getOwnerId(),
                    role != null ? role.name() : null,
                    d.isAllowEditorSnapshot(), d.isAllowEditorRestore(), d.getCurrentVersionId(),
                    d.getCreatedAt(), d.getUpdatedAt(),
                    d.getContent(),
                    owner ? d.getShareToken() : null,
                    owner && d.getSharePermission() != null ? d.getSharePermission().name() : null,
                    owner ? d.getShareExpiresAt() : null,
                    owner,
                    d.getServerSeq(), d.getLastFlushedSeq(), d.getObjectVersion());
        }
    }

    public record ExportDto(String diagramId, String name, String diagramType, String content) {

        public static ExportDto from(Diagram d) {
            return new ExportDto(d.getId(), d.getName(), d.getDiagramType(), d.getContent());
        }
    }
}
