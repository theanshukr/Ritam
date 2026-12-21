package com.ritam.risk.repository;

import com.ritam.risk.entity.RiskScoringConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface RiskScoringConfigurationRepository extends JpaRepository<RiskScoringConfiguration, UUID> {
    Optional<RiskScoringConfiguration> findFirstByIsActiveTrueOrderByCreatedAtDesc();
    Optional<RiskScoringConfiguration> findByVersionLabel(String versionLabel);
}
