package com.endpointsecurity.pipeline.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.endpointsecurity.pipeline.persistence.postgres.entity.AuditLogEntity;
import com.endpointsecurity.pipeline.persistence.postgres.repository.AuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    private AuditLogService service;

    @BeforeEach
    void setUp() {
        service = new AuditLogService(auditLogRepository);
    }

    @Test
    void logAccessShouldSaveAuditLogEntity() {
        when(auditLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        String remoteAddr = "localhost";
        service.logAccess("admin", "ADMIN", "GET", "/api/v1/summary/ep-1", 200, remoteAddr, 50);

        ArgumentCaptor<AuditLogEntity> captor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepository).save(captor.capture());

        AuditLogEntity entity = captor.getValue();
        assertEquals("admin", entity.getUsername());
        assertEquals("ADMIN", entity.getRole());
        assertEquals("GET", entity.getHttpMethod());
        assertEquals("/api/v1/summary/ep-1", entity.getRequestUri());
        assertEquals(200, entity.getResponseStatus());
        assertEquals(remoteAddr, entity.getRemoteAddr());
        assertEquals(50L, entity.getDurationMs());
    }

    @Test
    void logAccessShouldNotThrowOnRepositoryFailure() {
        when(auditLogRepository.save(any())).thenThrow(new RuntimeException("DB error"));

        assertDoesNotThrow(() -> service.logAccess("admin", "ADMIN", "GET", "/api/v1/alerts", 500, "remote-host", 100));
    }
}
