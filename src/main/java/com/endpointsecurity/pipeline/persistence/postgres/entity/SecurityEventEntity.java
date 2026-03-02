package com.endpointsecurity.pipeline.persistence.postgres.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(
        name = "security_events",
        indexes = {
            @Index(name = "idx_events_endpoint_timestamp", columnList = "endpointId, timestamp DESC"),
            @Index(name = "idx_events_endpoint_event_type", columnList = "endpointId, eventType"),
            @Index(name = "idx_events_endpoint_process", columnList = "endpointId, processName")
        })
public class SecurityEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private UUID eventId;

    @Column(nullable = false)
    private Instant timestamp;

    @Column(nullable = false)
    private String endpointId;

    @Column(nullable = false, length = 50)
    private String eventType;

    @Column(nullable = false, length = 100)
    private String userId;

    @Column(nullable = false)
    private String processName;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
