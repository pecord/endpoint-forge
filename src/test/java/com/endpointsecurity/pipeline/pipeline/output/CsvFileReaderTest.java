package com.endpointsecurity.pipeline.pipeline.output;

import static org.junit.jupiter.api.Assertions.*;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CsvFileReaderTest {

    private CsvFileReader reader;

    @BeforeEach
    void setUp() {
        JsonMapper jsonMapper = JsonMapper.builder().build();
        SecurityEventRecordMapper mapper = new SecurityEventRecordMapper(jsonMapper);
        reader = new CsvFileReader(mapper);
    }

    @Test
    void shouldSkipHeaderRow() {
        String header = "event_id,timestamp,endpoint_id,event_type,user_id,process_name,"
                + "is_alert,alert_score,alert_reason,mitre_technique_id,mitre_tactic,"
                + "attack_chain_id,score_breakdown";

        SecurityEvent result = reader.parseLine(header);

        assertNull(result);
    }

    @Test
    void shouldParseValidNonAlertCsvLine() {
        UUID eventId = UUID.randomUUID();
        String line = eventId + ",2026-02-28T10:00:00Z,ep-100,file_access,user-5,notepad.exe,false,,,,,,";

        SecurityEvent event = reader.parseLine(line);

        assertNotNull(event);
        assertEquals(eventId, event.getEventId());
        assertEquals("2026-02-28T10:00:00Z", event.getTimestamp().toString());
        assertEquals("ep-100", event.getEndpointId());
        assertEquals(EventType.FILE_ACCESS, event.getEventType());
        assertEquals("user-5", event.getUserId());
        assertEquals("notepad.exe", event.getProcessName());
        assertFalse(event.isAlert());
        assertNull(event.getAlertScore());
        assertNull(event.getAlertReason());
    }

    @Test
    void shouldParseAlertCsvLineWithAllFields() {
        UUID eventId = UUID.randomUUID();
        String line = eventId + ",2026-02-28T10:00:00Z,ep-200,process_start,user-3,mimikatz.exe,true,"
                + "92,Credential dumping detected,T1003.001,Credential Access,chain-42,"
                + "\"{\"\"processRarity\"\":20,\"\"tacticSeverity\"\":25}\"";

        SecurityEvent event = reader.parseLine(line);

        assertNotNull(event);
        assertTrue(event.isAlert());
        assertEquals(92, event.getAlertScore());
        assertEquals("Credential dumping detected", event.getAlertReason());
        assertEquals("T1003.001", event.getMitreTechniqueId());
        assertEquals("Credential Access", event.getMitreTactic());
        assertEquals("chain-42", event.getAttackChainId());
        assertNotNull(event.getScoreBreakdown());
        assertEquals(20, event.getScoreBreakdown().get("processRarity"));
        assertEquals(25, event.getScoreBreakdown().get("tacticSeverity"));
    }

    @Test
    void shouldHandleEmptyOptionalFields() {
        UUID eventId = UUID.randomUUID();
        String line = eventId + ",2026-02-28T10:00:00Z,ep-300,network_connection,user-7,curl.exe,false,,,,,,";

        SecurityEvent event = reader.parseLine(line);

        assertNotNull(event);
        assertFalse(event.isAlert());
        assertNull(event.getAlertScore());
        assertNull(event.getAlertReason());
        assertNull(event.getMitreTechniqueId());
        assertNull(event.getMitreTactic());
        assertNull(event.getAttackChainId());
        assertNull(event.getScoreBreakdown());
    }
}
