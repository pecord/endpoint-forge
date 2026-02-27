package com.endpointsecurity.pipeline.pipeline.stage;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.pipeline.anomaly.AnomalyDetector;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class AnomalyDetectionStage implements PipelineStage {

    private final AnomalyDetector anomalyDetector;

    public AnomalyDetectionStage(AnomalyDetector anomalyDetector) {
        this.anomalyDetector = anomalyDetector;
    }

    @Override
    public Optional<SecurityEvent> process(SecurityEvent event) {
        // Record the event for frequency tracking
        anomalyDetector.recordEvent(event.getEndpointId(), event.getProcessName());
        return Optional.of(event);
    }

    @Override
    public String name() {
        return "AnomalyDetection";
    }
}
