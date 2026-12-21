package com.ritam.reports.repository;

import com.ritam.reports.entity.EnvironmentalReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalReportRepository extends JpaRepository<EnvironmentalReport, UUID> {
    List<EnvironmentalReport> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<EnvironmentalReport> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
}
