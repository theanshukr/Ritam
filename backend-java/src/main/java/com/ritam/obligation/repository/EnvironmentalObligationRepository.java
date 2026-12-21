package com.ritam.obligation.repository;

import com.ritam.obligation.entity.EnvironmentalObligation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalObligationRepository extends JpaRepository<EnvironmentalObligation, UUID> {
    List<EnvironmentalObligation> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<EnvironmentalObligation> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
}
