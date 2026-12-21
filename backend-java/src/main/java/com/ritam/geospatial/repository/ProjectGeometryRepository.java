package com.ritam.geospatial.repository;

import com.ritam.geospatial.entity.ProjectGeometry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectGeometryRepository extends JpaRepository<ProjectGeometry, UUID> {
    List<ProjectGeometry> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    Optional<ProjectGeometry> findTopByProjectIdOrderByCreatedAtDesc(UUID projectId);

    @Query(value = "SELECT ST_Area(geometry_data::geography) / 10000.0 FROM project_geometry_versions WHERE id = :versionId", nativeQuery = true)
    Double computePostGisVersionAreaHectares(@Param("versionId") UUID versionId);
}
