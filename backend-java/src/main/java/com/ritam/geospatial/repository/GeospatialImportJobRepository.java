package com.ritam.geospatial.repository;

import com.ritam.geospatial.entity.GeospatialImportJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GeospatialImportJobRepository extends JpaRepository<GeospatialImportJob, UUID> {
    List<GeospatialImportJob> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
