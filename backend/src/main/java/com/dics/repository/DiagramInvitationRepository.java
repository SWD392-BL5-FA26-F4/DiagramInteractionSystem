package com.dics.repository;

import com.dics.entity.DiagramInvitation;
import com.dics.entity.InvitationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DiagramInvitationRepository extends JpaRepository<DiagramInvitation, String> {

    Optional<DiagramInvitation> findByToken(String token);

    Optional<DiagramInvitation> findByDiagramIdAndEmail(String diagramId, String email);

    Optional<DiagramInvitation> findByDiagramIdAndEmailAndStatus(
            String diagramId, String email, InvitationStatus status);

    List<DiagramInvitation> findByDiagramIdAndStatus(String diagramId, InvitationStatus status);
}
