package com.ritam.project.repository;

import com.ritam.project.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ProjectRepository extends JpaRepository<Project, UUID> {
    List<Project> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    @Query(value = "SELECT ST_Area(boundary::geography) / 10000.0 FROM projects WHERE id = :projectId", nativeQuery = true)
    Double computePostGisGeodeticAreaHectares(@Param("projectId") UUID projectId);
}
