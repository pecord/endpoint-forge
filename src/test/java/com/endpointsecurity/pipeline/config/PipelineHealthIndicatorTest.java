package com.endpointsecurity.pipeline.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.endpointsecurity.pipeline.ingestion.DataIngestionService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

@ExtendWith(MockitoExtension.class)
class PipelineHealthIndicatorTest {

    @Mock
    private DataIngestionService ingestionService;

    private SimpleMeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
    }

    private PipelineHealthIndicator createIndicator() {
        return new PipelineHealthIndicator(ingestionService, meterRegistry);
    }

    @Test
    void shouldReportUpWhenHealthy() {
        when(ingestionService.getPostgresCount()).thenReturn(100L);
        when(ingestionService.getMongoCount()).thenReturn(5L);

        Health health = createIndicator().health();

        assertEquals(Status.UP, health.getStatus());
        assertEquals(100L, health.getDetails().get("postgresNonAlertEvents"));
        assertEquals(5L, health.getDetails().get("mongoAlertEvents"));
        assertEquals(105L, health.getDetails().get("totalIngested"));
    }

    @Test
    void shouldReportDownWhenPgErrorsExist() {
        when(ingestionService.getPostgresCount()).thenReturn(0L);
        when(ingestionService.getMongoCount()).thenReturn(0L);

        meterRegistry.counter("ingestion.db.errors", "target", "postgres").increment();

        Health health = createIndicator().health();

        assertEquals(Status.DOWN, health.getStatus());
    }

    @Test
    void shouldReportDownWhenMongoErrorsExist() {
        when(ingestionService.getPostgresCount()).thenReturn(0L);
        when(ingestionService.getMongoCount()).thenReturn(0L);

        meterRegistry.counter("ingestion.db.errors", "target", "mongodb").increment();

        Health health = createIndicator().health();

        assertEquals(Status.DOWN, health.getStatus());
    }

    @Test
    void shouldReportDegradedWhenDeadLetterEventsExist() {
        when(ingestionService.getPostgresCount()).thenReturn(100L);
        when(ingestionService.getMongoCount()).thenReturn(5L);

        meterRegistry.counter("pipeline.dead.letter.written").increment(3);

        Health health = createIndicator().health();

        assertEquals(new Status("DEGRADED"), health.getStatus());
        assertEquals(3L, health.getDetails().get("deadLetterCount"));
    }

    @Test
    void shouldReportUpWithZeroMetrics() {
        when(ingestionService.getPostgresCount()).thenReturn(0L);
        when(ingestionService.getMongoCount()).thenReturn(0L);

        Health health = createIndicator().health();

        assertEquals(Status.UP, health.getStatus());
        assertEquals(0L, health.getDetails().get("deadLetterCount"));
    }

    @Test
    void downShouldOverrideDegraded() {
        when(ingestionService.getPostgresCount()).thenReturn(0L);
        when(ingestionService.getMongoCount()).thenReturn(0L);

        meterRegistry.counter("pipeline.dead.letter.written").increment(5);
        meterRegistry.counter("ingestion.db.errors", "target", "postgres").increment();

        Health health = createIndicator().health();

        assertEquals(Status.DOWN, health.getStatus());
    }
}
