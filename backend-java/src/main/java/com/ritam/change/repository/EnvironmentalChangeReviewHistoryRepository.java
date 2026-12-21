package com.ritam.change.repository;

import com.ritam.change.entity.EnvironmentalChangeReviewHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalChangeReviewHistoryRepository extends JpaRepository<EnvironmentalChangeReviewHistory, UUID> {
    List<EnvironmentalChangeReviewHistory> findByAssessmentIdOrderByCreatedAtDesc(UUID assessmentId);
    List<EnvironmentalChangeReviewHistory> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
