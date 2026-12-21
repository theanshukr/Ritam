package com.ritam.geospatial.repository;

import com.ritam.geospatial.entity.GeospatialReview;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GeospatialReviewRepository extends JpaRepository<GeospatialReview, UUID> {
    List<GeospatialReview> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
