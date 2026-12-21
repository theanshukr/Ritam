package com.ritam.document.repository;

import com.ritam.document.entity.DocumentExtraction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DocumentExtractionRepository extends JpaRepository<DocumentExtraction, UUID> {
    Optional<DocumentExtraction> findTopByDocumentIdOrderByCreatedAtDesc(UUID documentId);
}
