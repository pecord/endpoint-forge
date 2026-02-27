package com.endpointsecurity.pipeline.ingestion;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.persistence.mongo.document.AlertEventDocument;
import com.endpointsecurity.pipeline.persistence.mongo.repository.AlertEventRepository;
import com.endpointsecurity.pipeline.persistence.postgres.entity.SecurityEventEntity;
import com.endpointsecurity.pipeline.persistence.postgres.repository.SecurityEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class EventRouter {

    private static final Logger log = LoggerFactory.getLogger(EventRouter.class);

    private final SecurityEventRepository pgRepository;
    private final AlertEventRepository mongoRepository;

    public EventRouter(SecurityEventRepository pgRepository, AlertEventRepository mongoRepository) {
        this.pgRepository = pgRepository;
        this.mongoRepository = mongoRepository;
    }

    public void route(SecurityEvent event) {
        // Non-alert events go to PostgreSQL
        if (!event.isAlert()) {
            SecurityEventEntity entity = toPostgresEntity(event);
            pgRepository.save(entity);
        } else {
            // Alert events go to MongoDB
            AlertEventDocument document = toMongoDocument(event);
            mongoRepository.save(document);
        }
    }

    private SecurityEventEntity toPostgresEntity(SecurityEvent event) {
        SecurityEventEntity entity = new SecurityEventEntity();
        entity.setEventId(event.getEventId());
        entity.setTimestamp(event.getTimestamp());
        entity.setEndpointId(event.getEndpointId());
        entity.setEventType(event.getEventType().getValue());
        entity.setUserId(event.getUserId());
        entity.setProcessName(event.getProcessName());
        entity.setAlert(event.isAlert());
        return entity;
    }

    private AlertEventDocument toMongoDocument(SecurityEvent event) {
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
}
