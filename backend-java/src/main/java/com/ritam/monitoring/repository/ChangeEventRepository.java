package com.ritam.monitoring.repository;

import com.ritam.monitoring.entity.ChangeEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ChangeEventRepository extends JpaRepository<ChangeEvent, UUID> {
    List<ChangeEvent> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    @Query("SELECT c FROM ChangeEvent c JOIN com.ritam.project.entity.Project p ON c.projectId = p.id WHERE p.organizationId = :orgId ORDER BY c.createdAt DESC")
    List<ChangeEvent> findAllByOrganizationId(@Param("orgId") UUID orgId);
}
