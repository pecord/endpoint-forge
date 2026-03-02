package com.endpointsecurity.pipeline.pipeline.output;

import static org.junit.jupiter.api.Assertions.*;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class JsonlFileReaderTest {

    private JsonlFileReader reader;

    @BeforeEach
    void setUp() {
        JsonMapper jsonMapper = JsonMapper.builder().build();
        SecurityEventRecordMapper mapper = new SecurityEventRecordMapper(jsonMapper);
        reader = new JsonlFileReader(jsonMapper, mapper);
    }

    @Test
    void shouldParseNonAlertEvent() {
        String json = """
                {"event_id":"550e8400-e29b-41d4-a716-446655440000","timestamp":"2026-02-28T10:00:00Z","endpoint_id":"ep-1","event_type":"process_start","user_id":"user-1","process_name":"chrome.exe","is_alert":false}""";

        SecurityEvent event = reader.parseLine(json);

        assertEquals("550e8400-e29b-41d4-a716-446655440000", event.getEventId().toString());
        assertEquals("2026-02-28T10:00:00Z", event.getTimestamp().toString());
        assertEquals("ep-1", event.getEndpointId());
        assertEquals(EventType.PROCESS_START, event.getEventType());
        assertEquals("user-1", event.getUserId());
        assertEquals("chrome.exe", event.getProcessName());
        assertFalse(event.isAlert());
        assertNull(event.getAlertScore());
    }

    @Test
    void shouldParseAlertEventWithAllFields() {
        String json = """
                {"event_id":"550e8400-e29b-41d4-a716-446655440000","timestamp":"2026-02-28T10:00:00Z","endpoint_id":"ep-1","event_type":"network_connection","user_id":"user-1","process_name":"powershell.exe","is_alert":true,"alert_score":85,"alert_reason":"Suspicious outbound","mitre_technique_id":"T1059","mitre_tactic":"execution","attack_chain_id":"chain-001","score_breakdown":{"base":50,"mitre":35}}""";

        SecurityEvent event = reader.parseLine(json);

        assertTrue(event.isAlert());
        assertEquals(85, event.getAlertScore());
        assertEquals("Suspicious outbound", event.getAlertReason());
        assertEquals("T1059", event.getMitreTechniqueId());
        assertEquals("execution", event.getMitreTactic());
        assertEquals("chain-001", event.getAttackChainId());
        assertNotNull(event.getScoreBreakdown());
        assertEquals(50, event.getScoreBreakdown().get("base"));
        assertEquals(35, event.getScoreBreakdown().get("mitre"));
    }

    @Test
    void shouldHandleAlertWithMissingOptionalFields() {
        String json = """
                {"event_id":"550e8400-e29b-41d4-a716-446655440000","timestamp":"2026-02-28T10:00:00Z","endpoint_id":"ep-1","event_type":"file_access","user_id":"user-1","process_name":"cmd.exe","is_alert":true,"alert_score":30,"alert_reason":"Minor anomaly"}""";

        SecurityEvent event = reader.parseLine(json);

        assertTrue(event.isAlert());
        assertEquals(30, event.getAlertScore());
        assertNull(event.getMitreTechniqueId());
        assertNull(event.getAttackChainId());
        assertNull(event.getScoreBreakdown());
    }

    @Test
    void shouldHandleNullScoreBreakdown() {
        String json = """
                {"event_id":"550e8400-e29b-41d4-a716-446655440000","timestamp":"2026-02-28T10:00:00Z","endpoint_id":"ep-1","event_type":"process_start","user_id":"user-1","process_name":"chrome.exe","is_alert":false,"score_breakdown":null}""";

        SecurityEvent event = reader.parseLine(json);

        assertFalse(event.isAlert());
        assertNull(event.getScoreBreakdown());
    }

    @Test
    void shouldThrowOnInvalidJson() {
        assertThrows(IllegalArgumentException.class, () -> reader.parseLine("not-json"));
    }

    @Test
    void shouldReturnCorrectFormatName() {
        assertEquals("jsonl", reader.formatName());
    }

    @Test
    void shouldParseAllEventTypes() {
        for (EventType type : EventType.values()) {
            String json = String.format("""
                    {"event_id":"550e8400-e29b-41d4-a716-446655440000","timestamp":"2026-02-28T10:00:00Z","endpoint_id":"ep-1","event_type":"%s","user_id":"user-1","process_name":"test.exe","is_alert":false}""", type.getValue());

            SecurityEvent event = reader.parseLine(json);
            assertEquals(type, event.getEventType());
        }
    }
}
