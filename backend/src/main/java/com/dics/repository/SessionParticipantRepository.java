package com.dics.repository;

import com.dics.entity.SessionParticipant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SessionParticipantRepository extends JpaRepository<SessionParticipant, String> {

    List<SessionParticipant> findBySessionIdOrderByJoinedAtAsc(String sessionId);

    Optional<SessionParticipant> findBySessionIdAndUserIdAndLeftAtIsNull(String sessionId, String userId);

    long countBySessionIdAndLeftAtIsNull(String sessionId);

    List<SessionParticipant> findBySessionIdAndLeftAtIsNullOrderByJoinedAtDesc(String sessionId);

    void deleteBySessionId(String sessionId);
}
