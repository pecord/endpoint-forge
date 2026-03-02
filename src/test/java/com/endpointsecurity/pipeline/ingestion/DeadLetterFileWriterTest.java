package com.endpointsecurity.pipeline.ingestion;

import static org.junit.jupiter.api.Assertions.*;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class DeadLetterFileWriterTest {

    @TempDir
    Path tempDir;

    private DeadLetterFileWriter writer;
    private SimpleMeterRegistry meterRegistry;
    private Path deadLetterFile;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        deadLetterFile = tempDir.resolve("dead-letter.jsonl");
        writer = new DeadLetterFileWriter(
                deadLetterFile.toString(), JsonMapper.builder().build(), meterRegistry);
    }

    @Test
    void shouldWriteRedactedEventsToFile() throws Exception {
        SecurityEvent event = buildEvent();

        writer.write(List.of(event));

        assertTrue(Files.exists(deadLetterFile));
        List<String> lines = Files.readAllLines(deadLetterFile);
        assertEquals(1, lines.size());
        String line = lines.get(0);
        assertTrue(line.contains(event.getEventId().toString()), "Should contain eventId");
        assertTrue(line.contains(event.getEndpointId()), "Should contain endpointId");
        assertFalse(line.contains("userId"), "Should not contain userId");
        assertFalse(line.contains("processName"), "Should not contain processName");
        assertFalse(line.contains("scoreBreakdown"), "Should not contain scoreBreakdown");
    }

    @Test
    void shouldAppendMultipleWrites() throws Exception {
        writer.write(List.of(buildEvent()));
        writer.write(List.of(buildEvent(), buildEvent()));

        List<String> lines = Files.readAllLines(deadLetterFile);
        assertEquals(3, lines.size());
    }

    @Test
    void shouldIncrementCounter() {
        writer.write(List.of(buildEvent(), buildEvent()));

        double count =
                meterRegistry.find("pipeline.dead.letter.written").counter().count();
        assertEquals(2.0, count);
    }

    @Test
    void shouldHandleEmptyList() {
        writer.write(List.of());

        assertFalse(Files.exists(deadLetterFile));
    }

    private SecurityEvent buildEvent() {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId("ep-1")
                .eventType(EventType.PROCESS_START)
                .userId("user-1")
                .processName("test.exe")
                .isAlert(true)
                .alertScore(80)
                .alertReason("test")
                .build();
    }
}
