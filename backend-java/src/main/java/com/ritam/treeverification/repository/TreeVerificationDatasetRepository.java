package com.ritam.treeverification.repository;

import com.ritam.treeverification.entity.TreeVerificationDataset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TreeVerificationDatasetRepository extends JpaRepository<TreeVerificationDataset, UUID> {
    List<TreeVerificationDataset> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
