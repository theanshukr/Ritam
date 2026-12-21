package com.ritam.tree.repository;

import com.ritam.tree.entity.TreeTemporalMatch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TreeTemporalMatchRepository extends JpaRepository<TreeTemporalMatch, UUID> {
    List<TreeTemporalMatch> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<TreeTemporalMatch> findByComparisonStageId(UUID comparisonStageId);
}
