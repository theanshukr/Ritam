package com.ritam.communication.repository;

import com.ritam.communication.entity.DepartmentalCommunication;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DepartmentalCommunicationRepository extends JpaRepository<DepartmentalCommunication, UUID> {
    List<DepartmentalCommunication> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<DepartmentalCommunication> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
}
