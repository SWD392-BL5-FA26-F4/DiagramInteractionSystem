package com.dics.service;

import com.dics.dto.DiagramDtos;
import org.springframework.stereotype.Service;

/**
 * AutoSave (BR-17, STD-04, master §8.2): one-way delegate to the server-side
 * flush path. Client whole-document autosave is banned from the realtime flow
 * while a session is ACTIVE (BR-24); the only remaining whole-doc checkpoint
 * requires expectedVersion + expectedServerSeq (else 409). AutoSave NEVER
 * creates a DiagramVersion — snapshots are the explicit/policy path in VersionService.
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

    public DiagramDtos.DiagramDetailDto autoSaveChecked(String userId, String diagramId, String content,
                                                        Long expectedVersion, Long expectedServerSeq) {
        return diagramStorageService.saveContentChecked(userId, diagramId, content,
                expectedVersion, expectedServerSeq);
    }
}
