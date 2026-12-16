package com.dics.repository;

import com.dics.entity.DiagramVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DiagramVersionRepository extends JpaRepository<DiagramVersion, String> {

    List<DiagramVersion> findByDiagramIdOrderByVersionNumberDesc(String diagramId);

    Optional<DiagramVersion> findByIdAndDiagramId(String id, String diagramId);

    void deleteByDiagramId(String diagramId);

    @Query("SELECT MAX(v.versionNumber) FROM DiagramVersion v WHERE v.diagramId = :diagramId")
    Optional<Integer> findMaxVersionNumber(@Param("diagramId") String diagramId);

    Optional<com.dics.entity.DiagramVersion> findBySessionIdAndSource(String sessionId,
                                                                       com.dics.entity.VersionSource source);
}
