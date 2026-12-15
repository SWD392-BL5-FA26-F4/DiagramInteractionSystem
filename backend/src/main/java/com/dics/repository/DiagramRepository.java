package com.dics.repository;

import com.dics.entity.Diagram;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface DiagramRepository extends JpaRepository<Diagram, String> {

    List<Diagram> findByOwnerId(String ownerId);

    List<Diagram> findByIdIn(Collection<String> ids);

    Optional<Diagram> findByShareToken(String shareToken);
}
