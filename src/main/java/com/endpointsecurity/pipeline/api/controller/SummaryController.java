package com.endpointsecurity.pipeline.api.controller;

import com.endpointsecurity.pipeline.api.dto.response.EndpointSummaryResponse;
import com.endpointsecurity.pipeline.api.dto.response.FleetSummaryResponse;
import com.endpointsecurity.pipeline.service.SummaryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/summary")
@Profile({"api", "default"})
@Tag(name = "Summary", description = "Endpoint event summaries")
public class SummaryController {

    private final SummaryService summaryService;

    public SummaryController(SummaryService summaryService) {
        this.summaryService = summaryService;
    }

    @GetMapping("/{endpointId}")
    @Operation(
            summary = "Get event summary for a specific endpoint",
            description = "Returns total events, most frequent process, and event type breakdown")
    public ResponseEntity<EndpointSummaryResponse> getEndpointSummary(@PathVariable String endpointId) {
        return ResponseEntity.ok(summaryService.getEndpointSummary(endpointId));
    }

    @GetMapping
    @Operation(
            summary = "Get fleet-wide summary",
            description = "Returns aggregate statistics across all endpoints including top alerting endpoints")
    public ResponseEntity<FleetSummaryResponse> getFleetSummary() {
        return ResponseEntity.ok(summaryService.getFleetSummary());
    }
}
