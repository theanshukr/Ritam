package com.ritam.audit.repository;

import com.ritam.audit.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {
    Optional<AuditLog> findTopByOrderByCreatedAtDesc();
    List<AuditLog> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
    List<AuditLog> findByEntityTypeAndEntityIdOrderByCreatedAtDesc(String entityType, String entityId);
}
