package com.ritam.document.repository;

import com.ritam.document.entity.ExtractedCoordinate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ExtractedCoordinateRepository extends JpaRepository<ExtractedCoordinate, UUID> {
    List<ExtractedCoordinate> findByDocumentIdOrderBySourcePageAsc(UUID documentId);
    List<ExtractedCoordinate> findByProjectIdOrderBySourcePageAsc(UUID projectId);
    void deleteByDocumentId(UUID documentId);
}
