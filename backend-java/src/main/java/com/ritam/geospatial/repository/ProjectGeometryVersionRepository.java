package com.ritam.geospatial.repository;

import com.ritam.geospatial.entity.ProjectGeometryVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectGeometryVersionRepository extends JpaRepository<ProjectGeometryVersion, UUID> {
    List<ProjectGeometryVersion> findByProjectIdOrderByVersionNumberDesc(UUID projectId);
    List<ProjectGeometryVersion> findByProjectGeometryIdOrderByVersionNumberDesc(UUID projectGeometryId);
    Optional<ProjectGeometryVersion> findTopByProjectGeometryIdOrderByVersionNumberDesc(UUID projectGeometryId);
}
