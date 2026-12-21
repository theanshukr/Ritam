package com.ritam.tree.repository;

import com.ritam.tree.entity.TreeVerificationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TreeVerificationHistoryRepository extends JpaRepository<TreeVerificationHistory, UUID> {
    List<TreeVerificationHistory> findByTreeIdOrderByVerifiedAtDesc(UUID treeId);
}
