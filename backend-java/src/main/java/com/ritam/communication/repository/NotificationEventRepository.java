package com.ritam.communication.repository;

import com.ritam.communication.entity.NotificationEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationEventRepository extends JpaRepository<NotificationEvent, UUID> {
    List<NotificationEvent> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<NotificationEvent> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
    Optional<NotificationEvent> findFirstByProjectIdAndDedupKey(UUID projectId, String dedupKey);
}
