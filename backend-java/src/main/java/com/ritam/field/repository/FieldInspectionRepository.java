package com.ritam.field.repository;

import com.ritam.field.entity.FieldInspection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FieldInspectionRepository extends JpaRepository<FieldInspection, UUID> {
    List<FieldInspection> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<FieldInspection> findByAssignedInspectorIdOrderByCreatedAtDesc(UUID inspectorId);
}
