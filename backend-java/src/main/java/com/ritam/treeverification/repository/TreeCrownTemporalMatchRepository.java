package com.ritam.treeverification.repository;

import com.ritam.treeverification.entity.TreeCrownTemporalMatch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TreeCrownTemporalMatchRepository extends JpaRepository<TreeCrownTemporalMatch, UUID> {
    List<TreeCrownTemporalMatch> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<TreeCrownTemporalMatch> findByCurrentRunId(UUID currentRunId);
}
