package com.ritam.baseline.repository;

import com.ritam.baseline.entity.Baseline;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface BaselineRepository extends JpaRepository<Baseline, UUID> {
    List<Baseline> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    @Query("SELECT b FROM Baseline b JOIN com.ritam.project.entity.Project p ON b.projectId = p.id WHERE p.organizationId = :orgId ORDER BY b.createdAt DESC")
    List<Baseline> findAllByOrganizationId(@Param("orgId") UUID orgId);
}
