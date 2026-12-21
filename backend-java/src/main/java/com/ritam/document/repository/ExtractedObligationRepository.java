package com.ritam.document.repository;

import com.ritam.document.entity.ExtractedObligation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ExtractedObligationRepository extends JpaRepository<ExtractedObligation, UUID> {
    List<ExtractedObligation> findByDocumentIdOrderBySourcePageAsc(UUID documentId);
    void deleteByDocumentId(UUID documentId);
}
