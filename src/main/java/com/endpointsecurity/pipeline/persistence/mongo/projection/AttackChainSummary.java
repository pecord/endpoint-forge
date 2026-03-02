package com.endpointsecurity.pipeline.persistence.mongo.projection;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

public record AttackChainSummary(
        String attackChainId,
        String endpointId,
        int alertCount,
        int maxScore,
        Instant firstSeen,
        Instant lastSeen,
        List<String> tactics) {

    public String chainName() {
        return tactics.stream().distinct().collect(Collectors.joining(" → "));
    }
}
