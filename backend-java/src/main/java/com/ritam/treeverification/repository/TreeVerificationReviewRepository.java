package com.ritam.treeverification.repository;

import com.ritam.treeverification.entity.TreeVerificationReview;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TreeVerificationReviewRepository extends JpaRepository<TreeVerificationReview, UUID> {
    List<TreeVerificationReview> findByAnomalyIdOrderByReviewedAtDesc(UUID anomalyId);
    List<TreeVerificationReview> findByProjectIdOrderByReviewedAtDesc(UUID projectId);
}
