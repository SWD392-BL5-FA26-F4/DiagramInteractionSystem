package com.dics.repository;

import com.dics.entity.DiagramAccess;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DiagramAccessRepository extends JpaRepository<DiagramAccess, String> {

    List<DiagramAccess> findByDiagramId(String diagramId);

    List<DiagramAccess> findByUserId(String userId);

    Optional<DiagramAccess> findByDiagramIdAndUserId(String diagramId, String userId);

    void deleteByDiagramId(String diagramId);

    void deleteByDiagramIdAndUserId(String diagramId, String userId);
}
