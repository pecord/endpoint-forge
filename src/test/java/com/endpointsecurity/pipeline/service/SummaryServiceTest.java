package com.endpointsecurity.pipeline.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

import com.endpointsecurity.pipeline.api.dto.response.EndpointSummaryResponse;
import com.endpointsecurity.pipeline.api.dto.response.FleetSummaryResponse;
import com.endpointsecurity.pipeline.config.SummaryCaches;
import com.endpointsecurity.pipeline.domain.exception.EndpointNotFoundException;
import com.endpointsecurity.pipeline.persistence.mongo.projection.AttackChainSummary;
import com.endpointsecurity.pipeline.persistence.mongo.repository.AlertEventRepository;
import com.endpointsecurity.pipeline.persistence.postgres.repository.SecurityEventRepository;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SummaryServiceTest {

    @Mock
    private SecurityEventRepository eventRepository;

    @Mock
    private AlertEventRepository alertRepository;

    private SummaryService summaryService;

    @BeforeEach
    void setUp() {
        SummaryCaches caches = new SummaryCaches(
                Caffeine.newBuilder().build(), Caffeine.newBuilder().build());
        summaryService = new SummaryService(eventRepository, alertRepository, caches);
    }

    @Test
    void getEndpointSummaryShouldReturnCorrectTotals() {
        String endpointId = "endpoint-001";

        when(eventRepository.countByEndpointId(endpointId)).thenReturn(100L);
        when(eventRepository.findProcessCountsByEndpointId(endpointId))
                .thenReturn(List.of(new Object[] {"chrome.exe", 60L}, new Object[] {"notepad.exe", 40L}));
        when(eventRepository.findEventTypeCountsByEndpointId(endpointId))
                .thenReturn(
                        List.of(new Object[] {"process_start", 60L}, new Object[] {"file_access", 20L}, new Object[] {
                            "network_connection", 20L
                        }));

        EndpointSummaryResponse response = summaryService.getEndpointSummary(endpointId);

        assertEquals(100L, response.totalEvents());
        assertEquals("chrome.exe", response.mostFrequentProcess());
        assertEquals(3, response.eventTypeCounts().size());
    }

    @Test
    void getEndpointSummaryShouldThrowForUnknownEndpoint() {
        String endpointId = "nonexistent";
        when(eventRepository.countByEndpointId(endpointId)).thenReturn(0L);

        assertThrows(EndpointNotFoundException.class, () -> summaryService.getEndpointSummary(endpointId));
    }

    @Test
    void getEndpointSummaryShouldHandleNoProcessCounts() {
        String endpointId = "alert-only-endpoint";

        when(eventRepository.countByEndpointId(endpointId)).thenReturn(5L);
        when(eventRepository.findProcessCountsByEndpointId(endpointId)).thenReturn(List.of());
        when(eventRepository.findEventTypeCountsByEndpointId(endpointId)).thenReturn(List.of());

        EndpointSummaryResponse response = summaryService.getEndpointSummary(endpointId);

        assertEquals(5L, response.totalEvents());
        assertEquals("N/A", response.mostFrequentProcess());
    }

    @Test
    void getFleetSummaryShouldReturnAggregatedCounts() {
        when(eventRepository.countDistinctEndpoints()).thenReturn(3L);
        when(eventRepository.count()).thenReturn(1000L);
        when(alertRepository.count()).thenReturn(100L);
        when(alertRepository.findTopAlertingEndpoints()).thenReturn(List.of());
        when(eventRepository.findGlobalEventTypeCounts()).thenReturn(List.of());
        when(alertRepository.findRecentAttackChainSummaries()).thenReturn(List.of());

        FleetSummaryResponse response = summaryService.getFleetSummary();

        assertEquals(3L, response.totalEndpoints());
        assertEquals(1000L, response.totalEvents());
        assertEquals(100L, response.totalAlerts());
    }

    @Test
    void getFleetSummaryShouldMapAttackChainSummaries() {
        when(eventRepository.countDistinctEndpoints()).thenReturn(1L);
        when(eventRepository.count()).thenReturn(10L);
        when(alertRepository.count()).thenReturn(4L);
        when(alertRepository.findTopAlertingEndpoints()).thenReturn(List.of());
        when(eventRepository.findGlobalEventTypeCounts()).thenReturn(List.of());

        Instant first = Instant.parse("2026-02-28T10:00:00Z");
        Instant last = Instant.parse("2026-02-28T11:00:00Z");
        AttackChainSummary chainSummary = new AttackChainSummary(
                "chain-1",
                "ep-001",
                4,
                90,
                first,
                last,
                List.of("initial-access", "execution", "execution", "persistence"));
        when(alertRepository.findRecentAttackChainSummaries()).thenReturn(List.of(chainSummary));

        FleetSummaryResponse response = summaryService.getFleetSummary();

        assertEquals(1, response.recentAttackChains().size());
        FleetSummaryResponse.RecentAttackChain chain =
                response.recentAttackChains().get(0);
        assertEquals("chain-1", chain.attackChainId());
        assertEquals("ep-001", chain.endpointId());
        assertEquals("initial-access \u2192 execution \u2192 persistence", chain.chainName());
        assertEquals(4, chain.alertCount());
        assertEquals(90, chain.maxScore());
        assertEquals(first, chain.firstSeen());
        assertEquals(last, chain.lastSeen());
    }
}
