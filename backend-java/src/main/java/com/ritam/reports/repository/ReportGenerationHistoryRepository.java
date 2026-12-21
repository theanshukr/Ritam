package com.ritam.reports.repository;

import com.ritam.reports.entity.ReportGenerationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReportGenerationHistoryRepository extends JpaRepository<ReportGenerationHistory, UUID> {
    List<ReportGenerationHistory> findByReportIdOrderByCreatedAtDesc(UUID reportId);
}
