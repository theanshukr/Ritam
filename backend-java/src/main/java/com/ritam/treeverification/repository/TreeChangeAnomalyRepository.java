package com.ritam.treeverification.repository;

import com.ritam.treeverification.entity.TreeChangeAnomaly;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TreeChangeAnomalyRepository extends JpaRepository<TreeChangeAnomaly, UUID> {
    List<TreeChangeAnomaly> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
