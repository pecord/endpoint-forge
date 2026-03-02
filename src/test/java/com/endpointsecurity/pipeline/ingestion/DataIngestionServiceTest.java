package com.endpointsecurity.pipeline.ingestion;

import static org.junit.jupiter.api.Assertions.*;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DataIngestionServiceTest {

    private DataIngestionService service;

    @BeforeEach
    void setUp() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        service = new DataIngestionService(meterRegistry);
    }

    @Test
    void countersShouldStartAtZero() {
        assertEquals(0L, service.getPostgresCount());
        assertEquals(0L, service.getMongoCount());
    }
}
