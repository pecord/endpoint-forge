package com.endpointsecurity.pipeline.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.endpointsecurity.pipeline.api.dto.response.AlertListResponse;
import com.endpointsecurity.pipeline.api.mapper.AlertMapper;
import com.endpointsecurity.pipeline.persistence.mongo.document.AlertEventDocument;
import com.endpointsecurity.pipeline.persistence.mongo.repository.AlertEventRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class AlertServiceTest {

    @Mock
    private AlertEventRepository alertRepository;

    private AlertService alertService;

    @BeforeEach
    void setUp() {
        alertService = new AlertService(alertRepository, new AlertMapper());
    }

    @Test
    void shouldReturnRecentAlertsWithNoFilters() {
        AlertEventDocument doc = createAlert("evt-1", "endpoint-001", 85);
        when(alertRepository.findByOrderByTimestampDesc(any(PageRequest.class))).thenReturn(List.of(doc));

        AlertListResponse response = alertService.getAlerts(null, null, 20, 0);

        assertEquals(1, response.count());
        assertEquals(20, response.limit());
        assertEquals("evt-1", response.alerts().get(0).eventId());
        assertEquals(85, response.alerts().get(0).alertScore());
    }

    @Test
    void shouldFilterByEndpointId() {
        AlertEventDocument doc = createAlert("evt-2", "endpoint-002", 70);
        when(alertRepository.findByEndpointId(eq("endpoint-002"), any(PageRequest.class)))
                .thenReturn(List.of(doc));

        AlertListResponse response = alertService.getAlerts("endpoint-002", null, 20, 0);

        assertEquals(1, response.count());
        assertEquals("endpoint-002", response.alerts().get(0).endpointId());
    }

    @Test
    void shouldFilterByMinScore() {
        when(alertRepository.findByAlertScoreGreaterThanEqual(eq(80), any(PageRequest.class)))
                .thenReturn(List.of());

        AlertListResponse response = alertService.getAlerts(null, 80, 20, 0);

        assertEquals(0, response.count());
        verify(alertRepository).findByAlertScoreGreaterThanEqual(eq(80), any(PageRequest.class));
    }

    @Test
    void shouldFilterByBothEndpointAndMinScore() {
        AlertEventDocument doc = createAlert("evt-3", "endpoint-003", 90);
        when(alertRepository.findByEndpointIdAndAlertScoreGreaterThanEqual(
                        eq("endpoint-003"), eq(75), any(PageRequest.class)))
                .thenReturn(List.of(doc));

        AlertListResponse response = alertService.getAlerts("endpoint-003", 75, 20, 0);

        assertEquals(1, response.count());
        assertEquals(90, response.alerts().get(0).alertScore());
    }

    @Test
    void shouldReturnEmptyListWhenNoAlerts() {
        when(alertRepository.findByOrderByTimestampDesc(any(PageRequest.class))).thenReturn(List.of());

        AlertListResponse response = alertService.getAlerts(null, null, 20, 0);

        assertEquals(0, response.count());
        assertTrue(response.alerts().isEmpty());
    }

    @Test
    void shouldMapScoreBreakdownFromDocument() {
        AlertEventDocument doc = createAlert("evt-4", "endpoint-004", 88);
        doc.setScoreBreakdown(Map.of(
                "processRarity", 25, "tacticSeverity", 22, "timeOfDay", 15, "anomalyScore", 18, "parentProcess", 8));
        when(alertRepository.findByOrderByTimestampDesc(any(PageRequest.class))).thenReturn(List.of(doc));

        AlertListResponse response = alertService.getAlerts(null, null, 20, 0);

        assertNotNull(response.alerts().get(0).scoreBreakdown());
        assertEquals(25, response.alerts().get(0).scoreBreakdown().get("processRarity"));
    }

    private AlertEventDocument createAlert(String eventId, String endpointId, int score) {
        AlertEventDocument doc = new AlertEventDocument();
        doc.setEventId(eventId);
        doc.setTimestamp(Instant.now());
        doc.setEndpointId(endpointId);
        doc.setEventType("process_start");
        doc.setUserId("user-001");
        doc.setProcessName("powershell.exe");
        doc.setAlert(true);
        doc.setAlertScore(score);
        doc.setAlertReason("T1059.001 - Suspicious PowerShell execution");
        doc.setMitreTechniqueId("T1059.001");
        doc.setMitreTactic("Execution");
        doc.setAttackChainId("chain-001");
        return doc;
    }
}
