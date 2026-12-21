package com.ritam.document.repository;

import com.ritam.document.entity.DocumentProcessingJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentProcessingJobRepository extends JpaRepository<DocumentProcessingJob, UUID> {
    List<DocumentProcessingJob> findByDocumentIdOrderByCreatedAtDesc(UUID documentId);
    Optional<DocumentProcessingJob> findTopByDocumentIdOrderByCreatedAtDesc(UUID documentId);
}
