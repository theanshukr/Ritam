package com.ritam.digitaltwin.repository;

import com.ritam.digitaltwin.entity.DigitalTwinSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DigitalTwinSnapshotRepository extends JpaRepository<DigitalTwinSnapshot, UUID> {
    List<DigitalTwinSnapshot> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
