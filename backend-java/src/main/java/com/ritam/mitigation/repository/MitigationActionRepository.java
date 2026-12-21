package com.ritam.mitigation.repository;

import com.ritam.mitigation.entity.MitigationAction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface MitigationActionRepository extends JpaRepository<MitigationAction, UUID> {
    List<MitigationAction> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    @Query("SELECT m FROM MitigationAction m JOIN com.ritam.project.entity.Project p ON m.projectId = p.id WHERE p.organizationId = :orgId ORDER BY m.createdAt DESC")
    List<MitigationAction> findAllByOrganizationId(@Param("orgId") UUID orgId);
}
