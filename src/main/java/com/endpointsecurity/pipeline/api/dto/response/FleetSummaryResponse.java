package com.endpointsecurity.pipeline.api.dto.response;

import java.time.Instant;
import java.util.List;

public record FleetSummaryResponse(
        long totalEndpoints,
        long totalEvents,
        long totalAlerts,
        List<TopAlertingEndpoint> topAlertingEndpoints,
        List<EventTypeBreakdown> eventTypeDistribution,
        List<RecentAttackChain> recentAttackChains) {
    public record TopAlertingEndpoint(String endpointId, long alertCount, int highestScore) {}

    public record RecentAttackChain(
            String attackChainId,
            String endpointId,
            String chainName,
            int alertCount,
            int maxScore,
            Instant firstSeen,
            Instant lastSeen) {}
}
