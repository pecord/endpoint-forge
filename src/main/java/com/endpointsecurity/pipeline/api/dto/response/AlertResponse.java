package com.endpointsecurity.pipeline.api.dto.response;

import java.time.Instant;
import java.util.Map;

public record AlertResponse(
        String eventId,
        Instant timestamp,
        String endpointId,
        String eventType,
        String userId,
        String processName,
        int alertScore,
        String alertReason,
        String mitreTechniqueId,
        String mitreTactic,
        String attackChainId,
        Map<String, Integer> scoreBreakdown
) {}
