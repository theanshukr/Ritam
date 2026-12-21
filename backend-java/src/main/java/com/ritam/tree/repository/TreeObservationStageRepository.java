package com.ritam.tree.repository;

import com.ritam.tree.entity.TreeObservationStage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TreeObservationStageRepository extends JpaRepository<TreeObservationStage, UUID> {
    List<TreeObservationStage> findByProjectIdOrderByObservationDateAsc(UUID projectId);
}
