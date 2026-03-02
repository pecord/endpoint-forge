package com.endpointsecurity.pipeline.service;

import com.endpointsecurity.pipeline.persistence.postgres.entity.AuditLogEntity;
import com.endpointsecurity.pipeline.persistence.postgres.repository.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@Profile({"api", "default"})
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Async
    public void logAccess(
            String username, String role, String method, String uri, int status, String remoteAddr, long durationMs) {
        log.info(
                "AUDIT | user={} role={} method={} uri={} status={} ip={} duration={}ms",
                username,
                role,
                method,
                uri,
                status,
                remoteAddr,
                durationMs);

        try {
            auditLogRepository.save(new AuditLogEntity(username, role, method, uri, status, remoteAddr, durationMs));
        } catch (Exception e) {
            log.warn("Failed to persist audit log entry: {}", e.getMessage());
        }
    }
}
