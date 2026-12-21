package com.ritam.geospatial.repository;

import com.ritam.geospatial.entity.ProjectGeometrySource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProjectGeometrySourceRepository extends JpaRepository<ProjectGeometrySource, UUID> {
    List<ProjectGeometrySource> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
