package com.dics.service;

import com.dics.common.ApiException;
import com.dics.entity.Diagram;
import com.dics.entity.DiagramAccess;
import com.dics.entity.AccessPermission;
import com.dics.entity.EffectiveRole;
import com.dics.repository.DiagramAccessRepository;
import com.dics.repository.DiagramRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class PermissionChecker {

    private final DiagramRepository diagramRepository;
    private final DiagramAccessRepository diagramAccessRepository;

    public PermissionChecker(DiagramRepository diagramRepository,
                             DiagramAccessRepository diagramAccessRepository) {
        this.diagramRepository = diagramRepository;
        this.diagramAccessRepository = diagramAccessRepository;
    }

    public Optional<EffectiveRole> resolveEffectiveRole(String userId, Diagram diagram) {
        if (userId == null || diagram == null) {
            return Optional.empty();
        }
        if (userId.equals(diagram.getOwnerId())) {
            return Optional.of(EffectiveRole.OWNER);
        }
        Optional<DiagramAccess> access = diagramAccessRepository.findByDiagramIdAndUserId(diagram.getId(), userId);
        if (access.isPresent()) {
            AccessPermission p = access.get().getPermission();
            if (p == AccessPermission.EDITOR) {
                return Optional.of(EffectiveRole.EDITOR);
            }
            if (p == AccessPermission.VIEWER) {
                return Optional.of(EffectiveRole.VIEWER);
            }
        }
        return Optional.empty();
    }

    public boolean canView(String userId, Diagram diagram) {
        return resolveEffectiveRole(userId, diagram).isPresent();
    }

    public boolean canEdit(String userId, Diagram diagram) {
        return resolveEffectiveRole(userId, diagram)
                .map(r -> r.isAtLeast(EffectiveRole.EDITOR))
                .orElse(false);
    }

    public boolean canShare(String userId, Diagram diagram) {
        return resolveEffectiveRole(userId, diagram)
                .map(r -> r == EffectiveRole.OWNER)
                .orElse(false);
    }

    public boolean canViewVersions(String userId, Diagram diagram) {
        return resolveEffectiveRole(userId, diagram)
                .map(r -> r.isAtLeast(EffectiveRole.EDITOR))
                .orElse(false);
    }

    public boolean canSnapshot(String userId, Diagram diagram) {
        Optional<EffectiveRole> role = resolveEffectiveRole(userId, diagram);
        if (role.isEmpty()) {
            return false;
        }
        if (role.get() == EffectiveRole.OWNER) {
            return true;
        }
        return role.get() == EffectiveRole.EDITOR && diagram.isAllowEditorSnapshot();
    }

    public boolean canRestore(String userId, Diagram diagram) {
        Optional<EffectiveRole> role = resolveEffectiveRole(userId, diagram);
        if (role.isEmpty()) {
            return false;
        }
        if (role.get() == EffectiveRole.OWNER) {
            return true;
        }
        return role.get() == EffectiveRole.EDITOR && diagram.isAllowEditorRestore();
    }

    public void assertAuthenticated(String userId) {
        if (userId == null || userId.isBlank()) {
            throw ApiException.unauthorized("Authentication required");
        }
    }

    public Diagram assertCanView(String userId, Diagram diagram) {
        assertAuthenticated(userId);
        if (!canView(userId, diagram)) {
            throw ApiException.forbidden("You do not have permission to view this diagram");
        }
        return diagram;
    }

    public Diagram assertCanEdit(String userId, Diagram diagram) {
        assertAuthenticated(userId);
        if (!canEdit(userId, diagram)) {
            throw ApiException.forbidden("You do not have permission to edit this diagram");
        }
        return diagram;
    }

    public Diagram assertOwner(String userId, Diagram diagram) {
        assertAuthenticated(userId);
        if (!canShare(userId, diagram)) {
            throw ApiException.forbidden("Only the diagram owner can perform this action");
        }
        return diagram;
    }

    public Diagram assertCanViewVersions(String userId, Diagram diagram) {
        assertAuthenticated(userId);
        if (!canViewVersions(userId, diagram)) {
            throw ApiException.forbidden("You do not have permission to view versions of this diagram");
        }
        return diagram;
    }

    public Diagram assertCanSnapshot(String userId, Diagram diagram) {
        assertAuthenticated(userId);
        if (!canSnapshot(userId, diagram)) {
            throw ApiException.forbidden("You do not have permission to snapshot this diagram");
        }
        return diagram;
    }

    public Diagram assertCanRestore(String userId, Diagram diagram) {
        assertAuthenticated(userId);
        if (!canRestore(userId, diagram)) {
            throw ApiException.forbidden("You do not have permission to restore this diagram");
        }
        return diagram;
    }
}
