package com.endpointsecurity.pipeline.api.controller;

import com.endpointsecurity.pipeline.api.dto.response.AlertListResponse;
import com.endpointsecurity.pipeline.domain.exception.InvalidParameterException;
import com.endpointsecurity.pipeline.service.AlertService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/alerts")
@Tag(name = "Alerts", description = "Security alert retrieval (admin only)")
public class AlertController {

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    @GetMapping
    @Operation(summary = "Get security alerts",
            description = "Returns alerts filtered by endpoint_id and/or min_score. "
                    + "Without parameters, returns the 10 most recent alerts.")
    public ResponseEntity<AlertListResponse> getAlerts(
            @RequestParam(name = "endpoint_id", required = false) String endpointId,
            @RequestParam(name = "min_score", required = false) Integer minScore) {

        if (minScore != null && (minScore < 1 || minScore > 100)) {
            throw new InvalidParameterException("min_score must be between 1 and 100");
        }

        return ResponseEntity.ok(alertService.getAlerts(endpointId, minScore));
    }
}
