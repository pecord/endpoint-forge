package com.endpointsecurity.pipeline.pipeline.output;

import static org.junit.jupiter.api.Assertions.*;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class JsonlFileWriterTest {

    @TempDir
    Path tempDir;

    private JsonlFileWriter writer;
    private JsonMapper jsonMapper;

    @BeforeEach
    void setUp() throws IOException {
        jsonMapper = JsonMapper.builder().build();
        SecurityEventRecordMapper mapper = new SecurityEventRecordMapper(jsonMapper);
        String outputFile = tempDir.resolve("test-events.jsonl").toString();
        writer = new JsonlFileWriter(jsonMapper, mapper, outputFile, new SimpleMeterRegistry(), 100, 250, 4_194_304);
        writer.init();
    }

    @AfterEach
    void tearDown() {
        writer.shutdown();
    }

    @Test
    void shouldWriteNormalEventAsValidJsonl() throws IOException {
        UUID eventId = UUID.randomUUID();
        Instant now = Instant.parse("2025-06-15T10:30:00Z");

        SecurityEvent event = SecurityEvent.builder()
                .eventId(eventId)
                .timestamp(now)
                .endpointId("ep-100")
                .eventType(EventType.FILE_ACCESS)
                .userId("user-5")
                .processName("notepad.exe")
                .isAlert(false)
                .build();

        writer.write(event);
        writer.shutdown(); // flush buffer to disk before reading

        List<String> lines = Files.readAllLines(tempDir.resolve("test-events.jsonl"));
        assertEquals(1, lines.size());

        JsonNode node = jsonMapper.readTree(lines.getFirst());
        assertEquals(eventId.toString(), node.get("event_id").stringValue());
        assertEquals("2025-06-15T10:30:00Z", node.get("timestamp").stringValue());
        assertEquals("ep-100", node.get("endpoint_id").stringValue());
        assertEquals("file_access", node.get("event_type").stringValue());
        assertEquals("user-5", node.get("user_id").stringValue());
        assertEquals("notepad.exe", node.get("process_name").stringValue());
        assertFalse(node.get("is_alert").booleanValue());
        assertNull(node.get("alert_score"));
        assertNull(node.get("alert_reason"));
    }

    @Test
    void shouldWriteAlertEventWithAlertFields() throws IOException {
        UUID eventId = UUID.randomUUID();
        Instant now = Instant.parse("2025-06-15T03:00:00Z");

        SecurityEvent event = SecurityEvent.builder()
                .eventId(eventId)
                .timestamp(now)
                .endpointId("ep-200")
                .eventType(EventType.PROCESS_START)
                .userId("user-3")
                .processName("mimikatz.exe")
                .isAlert(true)
                .alertScore(92)
                .alertReason("Credential dumping detected")
                .mitreTechniqueId("T1003.001")
                .mitreTactic("Credential Access")
                .attackChainId("chain-42")
                .scoreBreakdown(Map.of("processRarity", 20, "tacticSeverity", 25))
                .build();

        writer.write(event);
        writer.shutdown(); // flush buffer to disk before reading

        List<String> lines = Files.readAllLines(tempDir.resolve("test-events.jsonl"));
        assertEquals(1, lines.size());

        JsonNode node = jsonMapper.readTree(lines.getFirst());
        assertTrue(node.get("is_alert").booleanValue());
        assertEquals(92, node.get("alert_score").intValue());
        assertEquals("Credential dumping detected", node.get("alert_reason").stringValue());
        assertEquals("T1003.001", node.get("mitre_technique_id").stringValue());
        assertEquals("Credential Access", node.get("mitre_tactic").stringValue());
        assertEquals("chain-42", node.get("attack_chain_id").stringValue());
        assertNotNull(node.get("score_breakdown"));
    }

    @Test
    void shouldWriteMultipleEventsAsMultipleLines() throws IOException {
        for (int i = 0; i < 3; i++) {
            SecurityEvent event = SecurityEvent.builder()
                    .eventId(UUID.randomUUID())
                    .timestamp(Instant.now())
                    .endpointId("ep-" + i)
                    .eventType(EventType.NETWORK_CONNECTION)
                    .userId("user-" + i)
                    .processName("chrome.exe")
                    .isAlert(false)
                    .build();
            writer.write(event);
        }
        writer.shutdown(); // flush buffer to disk before reading

        List<String> lines = Files.readAllLines(tempDir.resolve("test-events.jsonl"));
        assertEquals(3, lines.size());

        // Each line should be valid JSON
        for (String line : lines) {
            assertDoesNotThrow(() -> jsonMapper.readTree(line), "Each line should be valid JSON");
        }
    }
}
