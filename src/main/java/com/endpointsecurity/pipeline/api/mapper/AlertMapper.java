package com.endpointsecurity.pipeline.api.mapper;

import com.endpointsecurity.pipeline.api.dto.response.AlertResponse;
import com.endpointsecurity.pipeline.persistence.mongo.document.AlertEventDocument;
import org.springframework.stereotype.Component;

@Component
public class AlertMapper {

    public AlertResponse toResponse(AlertEventDocument doc) {
        return new AlertResponse(
                doc.getEventId(),
                doc.getTimestamp(),
                doc.getEndpointId(),
                doc.getEventType(),
                doc.getUserId(),
                doc.getProcessName(),
                doc.getAlertScore(),
                doc.getAlertReason(),
                doc.getMitreTechniqueId(),
                doc.getMitreTactic(),
                doc.getAttackChainId(),
                doc.getScoreBreakdown()
        );
    }
}
