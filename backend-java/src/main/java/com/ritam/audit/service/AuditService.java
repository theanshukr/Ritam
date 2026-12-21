package com.ritam.audit.service;

import com.ritam.audit.entity.AuditLog;
import com.ritam.audit.repository.AuditLogRepository;
import com.ritam.common.util.Sha256Util;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuditService {

    private static final String GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000";
    private final AuditLogRepository auditLogRepository;

    @Transactional
    public AuditLog record(UUID userId, UUID organizationId, String action, String entityType, String entityId, Map<String, Object> changes) {
        String prevHash = auditLogRepository.findTopByOrderByCreatedAtDesc()
                .map(AuditLog::getRecordHash)
                .orElse(GENESIS_HASH);

        String payload = String.join("|",
                prevHash,
                String.valueOf(userId),
                String.valueOf(organizationId),
                action,
                entityType,
                entityId,
                Instant.now().toString()
        );
        String recordHash = Sha256Util.sha256Hex(payload);

        AuditLog entry = AuditLog.builder()
                .userId(userId)
                .organizationId(organizationId)
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .changes(changes)
                .prevHash(prevHash)
                .recordHash(recordHash)
                .build();

        return auditLogRepository.save(entry);
    }
}
