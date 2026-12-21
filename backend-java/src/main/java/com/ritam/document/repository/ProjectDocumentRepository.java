package com.ritam.document.repository;

import com.ritam.document.entity.ProjectDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProjectDocumentRepository extends JpaRepository<ProjectDocument, UUID> {
    List<ProjectDocument> findByOrganizationIdOrderByUploadedAtDesc(UUID organizationId);
    List<ProjectDocument> findByProjectIdOrderByUploadedAtDesc(UUID projectId);
}
