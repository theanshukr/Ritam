package com.ritam.risk.repository;

import com.ritam.risk.entity.EnvironmentalRiskAlert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EnvironmentalRiskAlertRepository extends JpaRepository<EnvironmentalRiskAlert, UUID> {
    List<EnvironmentalRiskAlert> findByProjectIdOrderByDetectionDateDesc(UUID projectId);
    Optional<EnvironmentalRiskAlert> findFirstByProjectIdAndDedupKeyAndStatusIn(UUID projectId, String dedupKey, List<String> statuses);
}
