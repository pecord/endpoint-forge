package com.endpointsecurity.pipeline.api.dto.response;

import java.util.List;

public record FleetSummaryResponse(
        long totalEndpoints,
        long totalEvents,
        long totalAlerts,
        List<TopAlertingEndpoint> topAlertingEndpoints,
        List<EventTypeBreakdown> eventTypeDistribution
) {
    public record TopAlertingEndpoint(
            String endpointId,
            long alertCount,
            int highestScore
    ) {}
}
