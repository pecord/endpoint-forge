package com.endpointsecurity.pipeline.persistence.postgres.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;

@Getter
@Entity
@Table(name = "audit_log")
public class AuditLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant timestamp = Instant.now();

    @Column(nullable = false, length = 100)
    private String username;

    @Column(nullable = false, length = 50)
    private String role;

    @Column(nullable = false, length = 10)
    private String httpMethod;

    @Column(nullable = false, length = 500)
    private String requestUri;

    private Integer responseStatus;

    @Column(length = 50)
    private String remoteAddr;

    private Long durationMs;

    public AuditLogEntity() {}

    public AuditLogEntity(
            String username,
            String role,
            String httpMethod,
            String requestUri,
            Integer responseStatus,
            String remoteAddr,
            Long durationMs) {
        this.username = username;
        this.role = role;
        this.httpMethod = httpMethod;
        this.requestUri = requestUri;
        this.responseStatus = responseStatus;
        this.remoteAddr = remoteAddr;
        this.durationMs = durationMs;
    }
}
