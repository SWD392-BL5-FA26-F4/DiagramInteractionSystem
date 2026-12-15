package com.dics.service;

import com.dics.dto.DiagramDtos;
import org.springframework.stereotype.Service;

/**
 * AutoSave (BR-17, STD-04): persists the current {@code Diagram.content} only.
 * AutoSave NEVER creates a {@link com.dics.entity.DiagramVersion} — snapshots are
 * the separate explicit/policy path in {@link VersionService}.
 */
@Service
public class AutoSaveService {

    private final DiagramStorageService diagramStorageService;

    public AutoSaveService(DiagramStorageService diagramStorageService) {
        this.diagramStorageService = diagramStorageService;
    }

    public DiagramDtos.DiagramDetailDto autoSave(String userId, String diagramId, String content) {
        return diagramStorageService.saveContent(userId, diagramId, content);
    }
}
