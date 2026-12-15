package com.dics.dto;

import com.dics.entity.DiagramVersion;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;

public final class VersionDtos {

    private VersionDtos() {
    }

    public record CreateSnapshotRequest(String description) {
    }

    public record VersionSummaryDto(
            String versionId,
            String diagramId,
            int versionNumber,
            String description,
            String createdBy,
            String createdByName,
            Instant createdAt) {

        public static VersionSummaryDto from(DiagramVersion v, String createdByName) {
            return new VersionSummaryDto(v.getId(), v.getDiagramId(), v.getVersionNumber(),
                    v.getDescription(), v.getCreatedBy(), createdByName, v.getCreatedAt());
        }
    }

    public record VersionDetailDto(
            String versionId,
            String diagramId,
            int versionNumber,
            String description,
            String createdBy,
            String createdByName,
            Instant createdAt,
            String snapshot) {

        public static VersionDetailDto from(DiagramVersion v, String createdByName) {
            return new VersionDetailDto(v.getId(), v.getDiagramId(), v.getVersionNumber(),
                    v.getDescription(), v.getCreatedBy(), createdByName, v.getCreatedAt(), v.getSnapshot());
        }
    }

    public record ChangedObject(String objectId, JsonNode before, JsonNode after, List<String> changedFields) {
    }

    public record CompareResponse(
            VersionSummaryDto from,
            VersionSummaryDto to,
            List<String> addedObjectIds,
            List<String> removedObjectIds,
            List<ChangedObject> changed,
            boolean sameSchemaVersion) {
    }
}
