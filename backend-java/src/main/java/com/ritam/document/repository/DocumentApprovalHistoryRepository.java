package com.ritam.document.repository;

import com.ritam.document.entity.DocumentApprovalHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DocumentApprovalHistoryRepository extends JpaRepository<DocumentApprovalHistory, UUID> {
    List<DocumentApprovalHistory> findByDocumentIdOrderByCreatedAtDesc(UUID documentId);
}
