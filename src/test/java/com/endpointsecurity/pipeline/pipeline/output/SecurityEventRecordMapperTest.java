package com.endpointsecurity.pipeline.pipeline.output;

import static org.junit.jupiter.api.Assertions.*;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SecurityEventRecordMapperTest {

    private SecurityEventRecordMapper mapper;
    private JsonMapper jsonMapper;

    @BeforeEach
    void setUp() {
        jsonMapper = JsonMapper.builder().build();
        mapper = new SecurityEventRecordMapper(jsonMapper);
    }

    @Test
    void toRecordWithNonAlertShouldHaveCorrectKeys() {
        SecurityEvent event = buildNonAlertEvent();

        Map<String, Object> fields = mapper.toRecord(event);

        assertEquals(event.getEventId().toString(), fields.get("event_id"));
        assertEquals(event.getTimestamp().toString(), fields.get("timestamp"));
        assertEquals("endpoint-001", fields.get("endpoint_id"));
        assertEquals("process_start", fields.get("event_type"));
        assertEquals("user-001", fields.get("user_id"));
        assertEquals("chrome.exe", fields.get("process_name"));
        assertEquals(false, fields.get("is_alert"));

        assertFalse(fields.containsKey("alert_score"));
        assertFalse(fields.containsKey("alert_reason"));
        assertFalse(fields.containsKey("mitre_technique_id"));
        assertFalse(fields.containsKey("mitre_tactic"));
        assertFalse(fields.containsKey("attack_chain_id"));
        assertFalse(fields.containsKey("score_breakdown"));
    }

    @Test
    void toRecordWithAlertShouldIncludeAllAlertFields() {
        SecurityEvent event = buildAlertEvent();

        Map<String, Object> fields = mapper.toRecord(event);

        assertEquals(true, fields.get("is_alert"));
        assertEquals(85, fields.get("alert_score"));
        assertEquals("Suspicious process", fields.get("alert_reason"));
        assertEquals("T1059", fields.get("mitre_technique_id"));
        assertEquals("execution", fields.get("mitre_tactic"));
        assertEquals("chain-001", fields.get("attack_chain_id"));
        assertNotNull(fields.get("score_breakdown"));

        assertInstanceOf(Map.class, fields.get("score_breakdown"));
        Map<?, ?> breakdown = (Map<?, ?>) fields.get("score_breakdown");
        assertEquals(50, breakdown.get("base"));
        assertEquals(35, breakdown.get("mitre"));
    }

    @Test
    void fromRecordRoundTripShouldPreserveAllFields() {
        SecurityEvent original = buildAlertEvent();

        // toRecord → stringify values → fromRecord
        Map<String, Object> fields = mapper.toRecord(original);
        Map<String, String> stringFields = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : fields.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Map) {
                try {
                    stringFields.put(entry.getKey(), jsonMapper.writeValueAsString(value));
                } catch (Exception _) {
                    fail("Failed to serialize " + entry.getKey());
                }
            } else {
                stringFields.put(entry.getKey(), String.valueOf(value));
            }
        }

        SecurityEvent restored = mapper.fromRecord(stringFields);

        assertEquals(original.getEventId(), restored.getEventId());
        assertEquals(original.getTimestamp(), restored.getTimestamp());
        assertEquals(original.getEndpointId(), restored.getEndpointId());
        assertEquals(original.getEventType(), restored.getEventType());
        assertEquals(original.getUserId(), restored.getUserId());
        assertEquals(original.getProcessName(), restored.getProcessName());
        assertEquals(original.isAlert(), restored.isAlert());
        assertEquals(original.getAlertScore(), restored.getAlertScore());
        assertEquals(original.getAlertReason(), restored.getAlertReason());
        assertEquals(original.getMitreTechniqueId(), restored.getMitreTechniqueId());
        assertEquals(original.getMitreTactic(), restored.getMitreTactic());
        assertEquals(original.getAttackChainId(), restored.getAttackChainId());
        assertNotNull(restored.getScoreBreakdown());
    }

    @Test
    void fromRecordWithMissingOptionalFieldsShouldReturnDefaults() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("event_id", UUID.randomUUID().toString());
        fields.put("timestamp", "2026-02-28T10:00:00Z");
        fields.put("endpoint_id", "endpoint-001");
        fields.put("event_type", "file_access");
        fields.put("user_id", "user-001");
        fields.put("process_name", "notepad.exe");
        fields.put("is_alert", "false");

        SecurityEvent event = mapper.fromRecord(fields);

        assertFalse(event.isAlert());
        assertNull(event.getAlertScore());
        assertNull(event.getAlertReason());
        assertNull(event.getMitreTechniqueId());
        assertNull(event.getMitreTactic());
        assertNull(event.getAttackChainId());
        assertNull(event.getScoreBreakdown());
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

    private SecurityEvent buildAlertEvent() {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.parse("2026-02-28T10:00:00Z"))
                .endpointId("endpoint-001")
                .eventType(EventType.PROCESS_START)
                .userId("user-001")
                .processName("powershell.exe")
                .isAlert(true)
                .alertScore(85)
                .alertReason("Suspicious process")
                .mitreTechniqueId("T1059")
                .mitreTactic("execution")
                .attackChainId("chain-001")
                .scoreBreakdown(Map.of("base", 50, "mitre", 35))
                .build();
    }
}
