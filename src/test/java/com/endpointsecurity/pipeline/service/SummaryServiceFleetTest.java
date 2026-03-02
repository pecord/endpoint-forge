package com.endpointsecurity.pipeline.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

import com.endpointsecurity.pipeline.api.dto.response.EndpointSummaryResponse;
import com.endpointsecurity.pipeline.api.dto.response.FleetSummaryResponse;
import com.endpointsecurity.pipeline.config.SummaryCaches;
import com.endpointsecurity.pipeline.persistence.mongo.projection.AttackChainSummary;
import com.endpointsecurity.pipeline.persistence.mongo.projection.TopAlertingEndpoint;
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
class SummaryServiceFleetTest {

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
    void fleetSummaryShouldIncludeTopAlertingEndpoints() {
        when(eventRepository.countDistinctEndpoints()).thenReturn(5L);
        when(eventRepository.count()).thenReturn(500L);
        when(alertRepository.count()).thenReturn(50L);
        when(alertRepository.findTopAlertingEndpoints())
                .thenReturn(
                        List.of(new TopAlertingEndpoint("ep-1", 20L, 95), new TopAlertingEndpoint("ep-2", 10L, 80)));
        when(eventRepository.findGlobalEventTypeCounts()).thenReturn(List.of());
        when(alertRepository.findRecentAttackChainSummaries()).thenReturn(List.of());

        FleetSummaryResponse response = summaryService.getFleetSummary();

        assertEquals(2, response.topAlertingEndpoints().size());
        assertEquals("ep-1", response.topAlertingEndpoints().get(0).endpointId());
        assertEquals(20L, response.topAlertingEndpoints().get(0).alertCount());
        assertEquals(95, response.topAlertingEndpoints().get(0).highestScore());
    }

    @Test
    void fleetSummaryShouldIncludeEventTypeDistribution() {
        when(eventRepository.countDistinctEndpoints()).thenReturn(3L);
        when(eventRepository.count()).thenReturn(300L);
        when(alertRepository.count()).thenReturn(30L);
        when(alertRepository.findTopAlertingEndpoints()).thenReturn(List.of());
        when(eventRepository.findGlobalEventTypeCounts())
                .thenReturn(
                        List.of(new Object[] {"process_start", 200L}, new Object[] {"file_access", 80L}, new Object[] {
                            "network_connection", 20L
                        }));
        when(alertRepository.findRecentAttackChainSummaries()).thenReturn(List.of());

        FleetSummaryResponse response = summaryService.getFleetSummary();

        assertEquals(3, response.eventTypeDistribution().size());
        assertEquals("process_start", response.eventTypeDistribution().get(0).eventType());
        assertEquals(200L, response.eventTypeDistribution().get(0).count());
    }

    @Test
    void fleetSummaryShouldFilterZeroCountDistribution() {
        when(eventRepository.countDistinctEndpoints()).thenReturn(1L);
        when(eventRepository.count()).thenReturn(100L);
        when(alertRepository.count()).thenReturn(10L);
        when(alertRepository.findTopAlertingEndpoints()).thenReturn(List.of());
        when(eventRepository.findGlobalEventTypeCounts())
                .thenReturn(List.of(new Object[] {"process_start", 100L}, new Object[] {"file_access", 0L}));
        when(alertRepository.findRecentAttackChainSummaries()).thenReturn(List.of());

        FleetSummaryResponse response = summaryService.getFleetSummary();

        assertEquals(1, response.eventTypeDistribution().size());
        assertEquals("process_start", response.eventTypeDistribution().get(0).eventType());
    }

    @Test
    void fleetSummaryShouldGroupAttackChains() {
        Instant t1 = Instant.parse("2026-02-28T10:00:00Z");
        Instant t2 = Instant.parse("2026-02-28T10:05:00Z");
        Instant t3 = Instant.parse("2026-02-28T11:00:00Z");

        AttackChainSummary chain1 =
                new AttackChainSummary("chain-1", "ep-1", 2, 90, t1, t2, List.of("initial-access", "execution"));
        AttackChainSummary chain2 = new AttackChainSummary("chain-2", "ep-2", 1, 70, t3, t3, List.of("discovery"));

        when(eventRepository.countDistinctEndpoints()).thenReturn(2L);
        when(eventRepository.count()).thenReturn(200L);
        when(alertRepository.count()).thenReturn(20L);
        when(alertRepository.findTopAlertingEndpoints()).thenReturn(List.of());
        when(eventRepository.findGlobalEventTypeCounts()).thenReturn(List.of());
        when(alertRepository.findRecentAttackChainSummaries()).thenReturn(List.of(chain1, chain2));

        FleetSummaryResponse response = summaryService.getFleetSummary();

        assertEquals(2, response.recentAttackChains().size());

        FleetSummaryResponse.RecentAttackChain resultChain1 = response.recentAttackChains().stream()
                .filter(c -> "chain-1".equals(c.attackChainId()))
                .findFirst()
                .orElseThrow();
        assertEquals("ep-1", resultChain1.endpointId());
        assertEquals(2, resultChain1.alertCount());
        assertEquals(90, resultChain1.maxScore());
        assertEquals(t1, resultChain1.firstSeen());
        assertEquals(t2, resultChain1.lastSeen());
        assertTrue(resultChain1.chainName().contains("initial-access"));
        assertTrue(resultChain1.chainName().contains("execution"));
    }

    @Test
    void endpointSummaryShouldSortEventTypeCountsDescending() {
        when(eventRepository.countByEndpointId("ep-1")).thenReturn(100L);
        when(eventRepository.findProcessCountsByEndpointId("ep-1"))
                .thenReturn(List.<Object[]>of(new Object[] {"notepad.exe", 50L}));
        when(eventRepository.findEventTypeCountsByEndpointId("ep-1"))
                .thenReturn(List.<Object[]>of(
                        new Object[] {"file_access", 50L},
                        new Object[] {"network_connection", 40L},
                        new Object[] {"process_start", 10L}));

        EndpointSummaryResponse response = summaryService.getEndpointSummary("ep-1");

        assertEquals(3, response.eventTypeCounts().size());
        // Repository query returns ORDER BY cnt DESC: file_access(50) > network_connection(40) > process_start(10)
        assertEquals("file_access", response.eventTypeCounts().get(0).eventType());
        assertEquals("network_connection", response.eventTypeCounts().get(1).eventType());
        assertEquals("process_start", response.eventTypeCounts().get(2).eventType());
    }

    @Test
    void endpointSummaryShouldExcludeZeroCountEventTypes() {
        when(eventRepository.countByEndpointId("ep-1")).thenReturn(10L);
        when(eventRepository.findProcessCountsByEndpointId("ep-1")).thenReturn(List.of());
        when(eventRepository.findEventTypeCountsByEndpointId("ep-1"))
                .thenReturn(List.<Object[]>of(new Object[] {"process_start", 10L}));

        EndpointSummaryResponse response = summaryService.getEndpointSummary("ep-1");

        assertEquals(1, response.eventTypeCounts().size());
        assertEquals("process_start", response.eventTypeCounts().get(0).eventType());
    }
}
