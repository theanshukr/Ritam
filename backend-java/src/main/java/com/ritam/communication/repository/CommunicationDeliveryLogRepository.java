package com.ritam.communication.repository;

import com.ritam.communication.entity.CommunicationDeliveryLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CommunicationDeliveryLogRepository extends JpaRepository<CommunicationDeliveryLog, UUID> {
    List<CommunicationDeliveryLog> findByCommunicationIdOrderByCreatedAtDesc(UUID communicationId);
}
