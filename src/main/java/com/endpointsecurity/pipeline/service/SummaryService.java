package com.endpointsecurity.pipeline.service;

import com.endpointsecurity.pipeline.api.dto.response.EndpointSummaryResponse;
import com.endpointsecurity.pipeline.api.dto.response.EventTypeBreakdown;
import com.endpointsecurity.pipeline.api.dto.response.FleetSummaryResponse;
import com.endpointsecurity.pipeline.config.SummaryCaches;
import com.endpointsecurity.pipeline.domain.exception.EndpointNotFoundException;
import com.endpointsecurity.pipeline.persistence.mongo.projection.AttackChainSummary;
import com.endpointsecurity.pipeline.persistence.mongo.projection.TopAlertingEndpoint;
import com.endpointsecurity.pipeline.persistence.mongo.repository.AlertEventRepository;
import com.endpointsecurity.pipeline.persistence.postgres.repository.SecurityEventRepository;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile({"api", "default"})
public class SummaryService {

    private static final String FLEET_KEY = "fleet";

    private final SecurityEventRepository eventRepository;
    private final AlertEventRepository alertRepository;
    private final SummaryCaches caches;

    public SummaryService(
            SecurityEventRepository eventRepository, AlertEventRepository alertRepository, SummaryCaches caches) {
        this.eventRepository = eventRepository;
        this.alertRepository = alertRepository;
        this.caches = caches;
    }

    public EndpointSummaryResponse getEndpointSummary(String endpointId) {
        return caches.endpointSummary().get(endpointId, this::computeEndpointSummary);
    }

    public FleetSummaryResponse getFleetSummary() {
        return caches.fleetSummary().get(FLEET_KEY, k -> computeFleetSummary());
    }

    private EndpointSummaryResponse computeEndpointSummary(String endpointId) {
        long totalEvents = eventRepository.countByEndpointId(endpointId);
        if (totalEvents == 0) {
            throw new EndpointNotFoundException(endpointId);
        }

        List<Object[]> processCounts = eventRepository.findProcessCountsByEndpointId(endpointId);
        String mostFrequentProcess =
                processCounts.isEmpty() ? "N/A" : (String) processCounts.get(0)[0];

        List<Object[]> eventTypeCounts = eventRepository.findEventTypeCountsByEndpointId(endpointId);
        List<EventTypeBreakdown> breakdown = eventTypeCounts.stream()
                .filter(row -> ((Number) row[1]).longValue() > 0)
                .map(row -> new EventTypeBreakdown((String) row[0], ((Number) row[1]).longValue()))
                .toList();

        return new EndpointSummaryResponse(endpointId, totalEvents, mostFrequentProcess, breakdown);
    }

    private FleetSummaryResponse computeFleetSummary() {
        long totalEndpoints = eventRepository.countDistinctEndpoints();
        long totalEvents = eventRepository.count();
        long totalAlerts = alertRepository.count();

        List<TopAlertingEndpoint> topAlertingRows = alertRepository.findTopAlertingEndpoints();
        List<FleetSummaryResponse.TopAlertingEndpoint> topAlerting = topAlertingRows.stream()
                .map(row -> new FleetSummaryResponse.TopAlertingEndpoint(
                        row.endpointId(), row.alertCount(), row.maxScore()))
                .toList();

        List<Object[]> globalCounts = eventRepository.findGlobalEventTypeCounts();
        List<EventTypeBreakdown> distribution = globalCounts.stream()
                .filter(row -> row[1] != null && ((Number) row[1]).longValue() > 0)
                .map(row -> new EventTypeBreakdown((String) row[0], ((Number) row[1]).longValue()))
                .toList();

        List<AttackChainSummary> chainSummaries = alertRepository.findRecentAttackChainSummaries();
        List<FleetSummaryResponse.RecentAttackChain> recentChains = chainSummaries.stream()
                .map(s -> new FleetSummaryResponse.RecentAttackChain(
                        s.attackChainId(),
                        s.endpointId(),
                        s.chainName(),
                        s.alertCount(),
                        s.maxScore(),
                        s.firstSeen(),
                        s.lastSeen()))
                .toList();

        return new FleetSummaryResponse(
                totalEndpoints, totalEvents, totalAlerts, topAlerting, distribution, recentChains);
    }
}
