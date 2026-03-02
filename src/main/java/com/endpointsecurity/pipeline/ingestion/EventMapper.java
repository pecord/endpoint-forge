package com.endpointsecurity.pipeline.ingestion;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.persistence.mongo.document.AlertEventDocument;
import com.endpointsecurity.pipeline.persistence.postgres.entity.SecurityEventEntity;
import org.springframework.stereotype.Component;

@Component
public class EventMapper {

    public AlertEventDocument toDocument(SecurityEvent event) {
        AlertEventDocument doc = new AlertEventDocument();
        doc.setEventId(event.getEventId().toString());
        doc.setTimestamp(event.getTimestamp());
        doc.setEndpointId(event.getEndpointId());
        doc.setEventType(event.getEventType().getValue());
        doc.setUserId(event.getUserId());
        doc.setProcessName(event.getProcessName());
        doc.setAlert(true);
        doc.setAlertScore(event.getAlertScore());
        doc.setAlertReason(event.getAlertReason());
        doc.setMitreTechniqueId(event.getMitreTechniqueId());
        doc.setMitreTactic(event.getMitreTactic());
        doc.setAttackChainId(event.getAttackChainId());
        doc.setScoreBreakdown(event.getScoreBreakdown());
        return doc;
    }

    public SecurityEventEntity toEntity(SecurityEvent event) {
        SecurityEventEntity entity = new SecurityEventEntity();
        entity.setEventId(event.getEventId());
        entity.setTimestamp(event.getTimestamp());
        entity.setEndpointId(event.getEndpointId());
        entity.setEventType(event.getEventType().getValue());
        entity.setUserId(event.getUserId());
        entity.setProcessName(event.getProcessName());
        return entity;
    }
}
