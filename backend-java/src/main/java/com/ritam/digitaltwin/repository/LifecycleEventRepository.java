package com.ritam.digitaltwin.repository;

import com.ritam.digitaltwin.entity.LifecycleEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LifecycleEventRepository extends JpaRepository<LifecycleEvent, UUID> {
    List<LifecycleEvent> findByProjectIdOrderByOccurredAtAscRecordedAtAsc(UUID projectId);
}
