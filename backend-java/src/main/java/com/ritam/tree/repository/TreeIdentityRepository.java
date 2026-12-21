package com.ritam.tree.repository;

import com.ritam.tree.entity.TreeIdentity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TreeIdentityRepository extends JpaRepository<TreeIdentity, UUID> {
    Optional<TreeIdentity> findByTreeTag(String treeTag);
    List<TreeIdentity> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    @Query("SELECT t FROM TreeIdentity t JOIN com.ritam.project.entity.Project p ON t.projectId = p.id WHERE p.organizationId = :orgId ORDER BY t.createdAt DESC")
    List<TreeIdentity> findAllByOrganizationId(@Param("orgId") UUID orgId);
}
