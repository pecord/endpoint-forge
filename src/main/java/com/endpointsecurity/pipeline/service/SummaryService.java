package com.endpointsecurity.pipeline.service;

import com.endpointsecurity.pipeline.api.dto.response.EndpointSummaryResponse;
import com.endpointsecurity.pipeline.api.dto.response.EventTypeBreakdown;
import com.endpointsecurity.pipeline.api.dto.response.FleetSummaryResponse;
import com.endpointsecurity.pipeline.domain.exception.EndpointNotFoundException;
import com.endpointsecurity.pipeline.persistence.mongo.document.AlertEventDocument;
import com.endpointsecurity.pipeline.persistence.mongo.repository.AlertEventRepository;
import com.endpointsecurity.pipeline.persistence.postgres.repository.SecurityEventRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class SummaryService {

    private final SecurityEventRepository pgRepository;
    private final AlertEventRepository alertRepository;

    public SummaryService(SecurityEventRepository pgRepository, AlertEventRepository alertRepository) {
        this.pgRepository = pgRepository;
        this.alertRepository = alertRepository;
    }

    public EndpointSummaryResponse getEndpointSummary(String endpointId) {
        if (!pgRepository.existsByEndpointId(endpointId)) {
            throw new EndpointNotFoundException(endpointId);
        }

        long totalEvents = pgRepository.countByEndpointId(endpointId);

        // Most frequent process
        List<Object[]> processCounts = pgRepository.findProcessCountsByEndpointId(endpointId);
        String mostFrequentProcess = processCounts.isEmpty() ? "N/A" : (String) processCounts.get(0)[0];

        // Event type breakdown
        List<Object[]> typeCounts = pgRepository.findEventTypeCountsByEndpointId(endpointId);
        List<EventTypeBreakdown> eventTypeCounts = typeCounts.stream()
                .map(row -> new EventTypeBreakdown((String) row[0], (Long) row[1]))
                .toList();

        return new EndpointSummaryResponse(endpointId, totalEvents, mostFrequentProcess, eventTypeCounts);
    }

    public FleetSummaryResponse getFleetSummary() {
        long totalEndpoints = pgRepository.countDistinctEndpoints();
        long totalEvents = pgRepository.count();
        long totalAlerts = alertRepository.count();

        // Top alerting endpoints
        List<String> endpointIds = pgRepository.findDistinctEndpointIds();
        List<FleetSummaryResponse.TopAlertingEndpoint> topAlerting = new ArrayList<>();

        for (String endpointId : endpointIds) {
            long alertCount = alertRepository.countByEndpointId(endpointId);
            if (alertCount > 0) {
                List<AlertEventDocument> topAlert = alertRepository
                        .findByEndpointIdOrderByAlertScoreDesc(endpointId, PageRequest.of(0, 1));
                int highestScore = topAlert.isEmpty() ? 0 : topAlert.get(0).getAlertScore();
                topAlerting.add(new FleetSummaryResponse.TopAlertingEndpoint(
                        endpointId, alertCount, highestScore));
            }
        }
        topAlerting.sort((a, b) -> Long.compare(b.alertCount(), a.alertCount()));

        // Global event type distribution
        List<Object[]> globalCounts = pgRepository.findGlobalEventTypeCounts();
        List<EventTypeBreakdown> distribution = globalCounts.stream()
                .map(row -> new EventTypeBreakdown((String) row[0], (Long) row[1]))
                .toList();

        return new FleetSummaryResponse(totalEndpoints, totalEvents, totalAlerts, topAlerting, distribution);
    }
}
