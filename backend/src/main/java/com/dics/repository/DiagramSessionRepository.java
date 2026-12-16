package com.dics.repository;

import com.dics.entity.DiagramSession;
import com.dics.entity.SessionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface DiagramSessionRepository extends JpaRepository<DiagramSession, String> {

    Optional<DiagramSession> findByDiagramIdAndStatus(String diagramId, SessionStatus status);

    List<DiagramSession> findByDiagramIdOrderByStartedAtDesc(String diagramId);

    /** Grace sweeper candidates: ACTIVE sessions whose heartbeat expired before the cutoff. */
    List<DiagramSession> findByStatusAndLastActiveAtBefore(SessionStatus status, Instant cutoff);

    void deleteByDiagramId(String diagramId);
}
