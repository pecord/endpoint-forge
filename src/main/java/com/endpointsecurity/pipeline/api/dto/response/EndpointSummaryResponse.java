package com.endpointsecurity.pipeline.api.dto.response;

import java.util.List;

public record EndpointSummaryResponse(
        String endpointId,
        long totalEvents,
        String mostFrequentProcess,
        List<EventTypeBreakdown> eventTypeCounts
) {}
