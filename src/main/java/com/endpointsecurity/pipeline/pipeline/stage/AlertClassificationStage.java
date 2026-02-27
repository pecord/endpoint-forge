package com.endpointsecurity.pipeline.pipeline.stage;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class AlertClassificationStage implements PipelineStage {

    @Override
    public Optional<SecurityEvent> process(SecurityEvent event) {
        // Set is_alert based on presence of alert_score, per spec
        boolean isAlert = event.getAlertScore() != null && event.getAlertScore() > 0;
        event.setAlert(isAlert);
        return Optional.of(event);
    }

    @Override
    public String name() {
        return "AlertClassification";
    }
}
