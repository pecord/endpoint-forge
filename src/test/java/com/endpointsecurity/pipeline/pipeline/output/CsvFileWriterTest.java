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
import tools.jackson.databind.json.JsonMapper;

class CsvFileWriterTest {

    @TempDir
    Path tempDir;

    private CsvFileWriter writer;

    @BeforeEach
    void setUp() throws IOException {
        JsonMapper jsonMapper = JsonMapper.builder().build();
        SecurityEventRecordMapper mapper = new SecurityEventRecordMapper(jsonMapper);
        String outputFile = tempDir.resolve("test-events.csv").toString();
        writer = new CsvFileWriter(jsonMapper, mapper, outputFile, new SimpleMeterRegistry(), 100, 250, 4_194_304);
        writer.init();
    }

    @AfterEach
    void tearDown() {
        writer.shutdown();
    }

    @Test
    void shouldWriteHeaderOnFirstCall() throws IOException {
        SecurityEvent event = buildNonAlertEvent();

        writer.write(event);
        writer.shutdown();

        List<String> lines = Files.readAllLines(tempDir.resolve("test-events.csv"));
        assertEquals(2, lines.size());
        assertEquals(String.join(",", CsvFileWriter.COLUMNS), lines.get(0));
    }

    @Test
    void shouldWriteCorrectCsvRowForNonAlertEvent() throws IOException {
        UUID eventId = UUID.randomUUID();
        Instant now = Instant.parse("2026-02-28T10:00:00Z");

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
        writer.shutdown();

        List<String> lines = Files.readAllLines(tempDir.resolve("test-events.csv"));
        assertEquals(2, lines.size());

        List<String> values = CsvFileReader.parseCsvLine(lines.get(1));
        assertEquals(eventId.toString(), values.get(0));
        assertEquals("2026-02-28T10:00:00Z", values.get(1));
        assertEquals("ep-100", values.get(2));
        assertEquals("file_access", values.get(3));
        assertEquals("user-5", values.get(4));
        assertEquals("notepad.exe", values.get(5));
        assertEquals("false", values.get(6));

        // Alert fields should be empty
        assertEquals("", values.get(7)); // alert_score
        assertEquals("", values.get(8)); // alert_reason
    }

    @Test
    void shouldWriteAlertEventWithAllFields() throws IOException {
        SecurityEvent event = SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.parse("2026-02-28T10:00:00Z"))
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
        writer.shutdown();

        List<String> lines = Files.readAllLines(tempDir.resolve("test-events.csv"));
        assertEquals(2, lines.size());

        List<String> values = CsvFileReader.parseCsvLine(lines.get(1));
        assertEquals("true", values.get(6)); // is_alert
        assertEquals("92", values.get(7)); // alert_score
        assertEquals("Credential dumping detected", values.get(8)); // alert_reason
        assertEquals("T1003.001", values.get(9)); // mitre_technique_id
        assertEquals("Credential Access", values.get(10)); // mitre_tactic
        assertEquals("chain-42", values.get(11)); // attack_chain_id
        assertFalse(values.get(12).isEmpty()); // score_breakdown should be JSON
    }

    @Test
    void shouldOnlyWriteHeaderOnce() throws IOException {
        writer.write(buildNonAlertEvent());
        writer.write(buildNonAlertEvent());
        writer.shutdown();

        List<String> lines = Files.readAllLines(tempDir.resolve("test-events.csv"));
        assertEquals(3, lines.size());
        assertEquals(String.join(",", CsvFileWriter.COLUMNS), lines.get(0));
    }

    private SecurityEvent buildNonAlertEvent() {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.parse("2026-02-28T10:00:00Z"))
                .endpointId("endpoint-001")
                .eventType(EventType.PROCESS_START)
                .userId("user-001")
                .processName("chrome.exe")
                .isAlert(false)
                .build();
    }
}
