package com.ritam.compliance.repository;

import com.ritam.compliance.entity.ComplianceRuleVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ComplianceRuleVersionRepository extends JpaRepository<ComplianceRuleVersion, UUID> {
    Optional<ComplianceRuleVersion> findFirstByIsActiveTrueOrderByCreatedAtDesc();
    Optional<ComplianceRuleVersion> findByVersionLabel(String versionLabel);
}
