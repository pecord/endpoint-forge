package com.endpointsecurity.pipeline.pipeline.stage;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TimestampNormalizationStageTest {

    private final TimestampNormalizationStage stage = new TimestampNormalizationStage();

    @Test
    void shouldNormalizeTimestampToMillisecondPrecision() {
        // Nano-precision timestamp
        Instant nanoTimestamp = Instant.parse("2025-01-15T10:30:00.123456789Z");
        SecurityEvent event = buildEvent(nanoTimestamp);

        Optional<SecurityEvent> result = stage.process(event);

        assertTrue(result.isPresent());
        Instant normalized = result.get().getTimestamp();
        assertEquals(Instant.parse("2025-01-15T10:30:00.123Z"), normalized);
    }

    @Test
    void shouldSetTimestampIfNull() {
        SecurityEvent event = buildEvent(null);
        Instant before = Instant.now();

        Optional<SecurityEvent> result = stage.process(event);

        assertTrue(result.isPresent());
        assertNotNull(result.get().getTimestamp());
        assertTrue(result.get().getTimestamp().isAfter(before.minusSeconds(1)));
    }

    @Test
    void shouldAlwaysReturnEvent() {
        SecurityEvent event = buildEvent(Instant.now());
        Optional<SecurityEvent> result = stage.process(event);
        assertTrue(result.isPresent());
    }

    private SecurityEvent buildEvent(Instant timestamp) {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(timestamp)
                .endpointId(UUID.randomUUID().toString())
                .eventType(EventType.FILE_ACCESS)
                .userId("user-001")
                .processName("test.exe")
                .build();
    }
}
