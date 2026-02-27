package com.endpointsecurity.pipeline.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    @Async
    public void logAccess(String username, String role, String method, String uri,
                          int status, String remoteAddr, long durationMs) {
        log.info("AUDIT | user={} role={} method={} uri={} status={} ip={} duration={}ms",
                username, role, method, uri, status, remoteAddr, durationMs);
    }
}
