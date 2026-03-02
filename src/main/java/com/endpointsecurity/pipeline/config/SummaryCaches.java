package com.endpointsecurity.pipeline.config;

import com.endpointsecurity.pipeline.api.dto.response.EndpointSummaryResponse;
import com.endpointsecurity.pipeline.api.dto.response.FleetSummaryResponse;
import com.endpointsecurity.pipeline.ingestion.IngestionBatchEvent;
import com.github.benmanes.caffeine.cache.Cache;
import java.util.Set;
import org.springframework.context.event.EventListener;

public class SummaryCaches {

    private final Cache<String, EndpointSummaryResponse> endpointSummary;
    private final Cache<String, FleetSummaryResponse> fleetSummary;

    public SummaryCaches(
            Cache<String, EndpointSummaryResponse> endpointSummary, Cache<String, FleetSummaryResponse> fleetSummary) {
        this.endpointSummary = endpointSummary;
        this.fleetSummary = fleetSummary;
    }

    public Cache<String, EndpointSummaryResponse> endpointSummary() {
        return endpointSummary;
    }

    public Cache<String, FleetSummaryResponse> fleetSummary() {
        return fleetSummary;
    }

    @EventListener
    public void onIngestionBatch(IngestionBatchEvent event) {
        invalidateEndpoints(event.endpointIds());
        invalidateFleet();
    }

    public void invalidateEndpoints(Set<String> endpointIds) {
        endpointSummary.invalidateAll(endpointIds);
    }

    public void invalidateFleet() {
        fleetSummary.invalidateAll();
    }
}
