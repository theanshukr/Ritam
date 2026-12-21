package com.ritam.reports.repository;

import com.ritam.reports.entity.ReportTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReportTemplateRepository extends JpaRepository<ReportTemplate, UUID> {
    List<ReportTemplate> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
}
