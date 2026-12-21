package com.ritam.document.repository;

import com.ritam.document.entity.ProjectGeometryReview;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ProjectGeometryReviewRepository extends JpaRepository<ProjectGeometryReview, UUID> {
    Optional<ProjectGeometryReview> findTopByDocumentIdOrderByCreatedAtDesc(UUID documentId);
}
