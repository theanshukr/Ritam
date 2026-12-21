package com.ritam.document.repository;

import com.ritam.document.entity.ExtractedProjectInformation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ExtractedProjectInformationRepository extends JpaRepository<ExtractedProjectInformation, UUID> {
    Optional<ExtractedProjectInformation> findByDocumentId(UUID documentId);
}
