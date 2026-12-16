package com.dics.service;

import com.dics.entity.AccessPermission;
import com.dics.entity.DiagramAccess;
import com.dics.entity.EffectiveRole;
import com.dics.repository.DiagramAccessRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * RAM membership cache (master v1.2 §9.3, BR-33): {@code (diagramId,userId) -> {role, checkedAt}}.
 * Authorization truth at subscribe/op time. Cache miss = exactly one DB lookup
 * (in {@link PermissionChecker}); hits never touch the DB. Entries are evicted
 * (+ live subscription dropped by callers) on grant-change/downgrade/revoke/redeem/leave-end.
 */
@Component
public class MembershipCache {

    public record Entry(EffectiveRole role, Instant checkedAt) {
    }

    private record Key(String diagramId, String userId) {
    }

    private final DiagramAccessRepository diagramAccessRepository;
    private final ConcurrentHashMap<Key, Entry> cache = new ConcurrentHashMap<>();

    public MembershipCache(DiagramAccessRepository diagramAccessRepository) {
        this.diagramAccessRepository = diagramAccessRepository;
    }

    /** Fast path: cached role only, no DB. Empty = miss (caller decides whether to fall back to DB). */
    public Optional<EffectiveRole> resolveCached(String diagramId, String userId) {
        if (diagramId == null || userId == null) {
            return Optional.empty();
        }
        Entry e = cache.get(new Key(diagramId, userId));
        return e != null ? Optional.ofNullable(e.role()) : Optional.empty();
    }

    public boolean isCached(String diagramId, String userId) {
        return diagramId != null && userId != null && cache.containsKey(new Key(diagramId, userId));
    }

    /** Resolve via DB (single lookup) and populate the cache. Owner is handled by PermissionChecker. */
    public Optional<EffectiveRole> resolveAndCache(String diagramId, String userId) {
        if (diagramId == null || userId == null) {
            return Optional.empty();
        }
        Optional<DiagramAccess> access = diagramAccessRepository.findByDiagramIdAndUserId(diagramId, userId);
        Optional<EffectiveRole> role = access.map(a -> a.getPermission() == AccessPermission.EDITOR
                ? EffectiveRole.EDITOR : EffectiveRole.VIEWER);
        put(diagramId, userId, role.orElse(null));
        return role;
    }

    public void put(String diagramId, String userId, EffectiveRole role) {
        if (diagramId == null || userId == null) {
            return;
        }
        cache.put(new Key(diagramId, userId), new Entry(role, Instant.now()));
    }

    public void evict(String diagramId, String userId) {
        if (diagramId != null && userId != null) {
            cache.remove(new Key(diagramId, userId));
        }
    }

    public void evictDiagram(String diagramId) {
        if (diagramId != null) {
            cache.keySet().removeIf(k -> k.diagramId().equals(diagramId));
        }
    }

    /** Snapshot of cached members for a diagram (presence fallback / diagnostics). */
    public Map<String, EffectiveRole> snapshot(String diagramId) {
        Map<String, EffectiveRole> out = new ConcurrentHashMap<>();
        cache.forEach((k, v) -> {
            if (k.diagramId().equals(diagramId) && v.role() != null) {
                out.put(k.userId(), v.role());
            }
        });
        return out;
    }
}
