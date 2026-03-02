package com.endpointsecurity.pipeline.pipeline.output;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
public class SecurityEventRecordMapper {

    private static final Logger log = LoggerFactory.getLogger(SecurityEventRecordMapper.class);
    private static final TypeReference<Map<String, Integer>> SCORE_BREAKDOWN_TYPE = new TypeReference<>() {};

    static final String FIELD_EVENT_ID = "event_id";
    static final String FIELD_TIMESTAMP = "timestamp";
    static final String FIELD_ENDPOINT_ID = "endpoint_id";
    static final String FIELD_EVENT_TYPE = "event_type";
    static final String FIELD_USER_ID = "user_id";
    static final String FIELD_PROCESS_NAME = "process_name";
    static final String FIELD_IS_ALERT = "is_alert";
    static final String FIELD_ALERT_SCORE = "alert_score";
    static final String FIELD_ALERT_REASON = "alert_reason";
    static final String FIELD_MITRE_TECHNIQUE_ID = "mitre_technique_id";
    static final String FIELD_MITRE_TACTIC = "mitre_tactic";
    static final String FIELD_ATTACK_CHAIN_ID = "attack_chain_id";
    static final String FIELD_SCORE_BREAKDOWN = "score_breakdown";

    private final JsonMapper objectMapper;

    public SecurityEventRecordMapper(JsonMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> toRecord(SecurityEvent event) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put(FIELD_EVENT_ID, event.getEventId().toString());
        fields.put(FIELD_TIMESTAMP, event.getTimestamp().toString());
        fields.put(FIELD_ENDPOINT_ID, event.getEndpointId());
        fields.put(FIELD_EVENT_TYPE, event.getEventType().getValue());
        fields.put(FIELD_USER_ID, event.getUserId());
        fields.put(FIELD_PROCESS_NAME, event.getProcessName());
        fields.put(FIELD_IS_ALERT, event.isAlert());

        if (event.isAlert()) {
            putAlertFields(fields, event);
        }

        return fields;
    }

    private void putAlertFields(Map<String, Object> fields, SecurityEvent event) {
        if (event.getAlertScore() != null) {
            fields.put(FIELD_ALERT_SCORE, event.getAlertScore());
        }
        if (event.getAlertReason() != null) {
            fields.put(FIELD_ALERT_REASON, event.getAlertReason());
        }
        if (event.getMitreTechniqueId() != null) {
            fields.put(FIELD_MITRE_TECHNIQUE_ID, event.getMitreTechniqueId());
            fields.put(FIELD_MITRE_TACTIC, event.getMitreTactic());
        }
        if (event.getAttackChainId() != null) {
            fields.put(FIELD_ATTACK_CHAIN_ID, event.getAttackChainId());
        }
        if (event.getScoreBreakdown() != null) {
            fields.put(FIELD_SCORE_BREAKDOWN, event.getScoreBreakdown());
        }
    }

    public SecurityEvent fromRecord(Map<String, String> fields) {
        SecurityEvent.Builder builder = SecurityEvent.builder()
                .eventId(UUID.fromString(fields.get(FIELD_EVENT_ID)))
                .timestamp(Instant.parse(fields.get(FIELD_TIMESTAMP)))
                .endpointId(fields.get(FIELD_ENDPOINT_ID))
                .eventType(EventType.fromValue(fields.get(FIELD_EVENT_TYPE)))
                .userId(fields.get(FIELD_USER_ID))
                .processName(fields.get(FIELD_PROCESS_NAME))
                .isAlert(Boolean.parseBoolean(fields.get(FIELD_IS_ALERT)));

        if (Boolean.parseBoolean(fields.get(FIELD_IS_ALERT))) {
            applyOptionalAlertFields(builder, fields);
            applyScoreBreakdown(builder, fields);
        }

        return builder.build();
    }

    public SecurityEvent fromObjectRecord(Map<Object, Object> body) {
        SecurityEvent.Builder builder = SecurityEvent.builder()
                .eventId(UUID.fromString(str(body.get(FIELD_EVENT_ID))))
                .timestamp(Instant.parse(str(body.get(FIELD_TIMESTAMP))))
                .endpointId(str(body.get(FIELD_ENDPOINT_ID)))
                .eventType(EventType.fromValue(str(body.get(FIELD_EVENT_TYPE))))
                .userId(str(body.get(FIELD_USER_ID)))
                .processName(str(body.get(FIELD_PROCESS_NAME)))
                .isAlert(Boolean.parseBoolean(str(body.get(FIELD_IS_ALERT))));

        if (Boolean.parseBoolean(str(body.get(FIELD_IS_ALERT)))) {
            applyOptionalAlertFieldsFromObject(builder, body);
            applyScoreBreakdownFromObject(builder, body);
        }

        return builder.build();
    }

    private void applyOptionalAlertFields(SecurityEvent.Builder builder, Map<String, String> fields) {
        setIfPresent(fields, FIELD_ALERT_SCORE, v -> builder.alertScore(Integer.parseInt(v)));
        setIfPresent(fields, FIELD_ALERT_REASON, builder::alertReason);
        setIfPresent(fields, FIELD_MITRE_TECHNIQUE_ID, builder::mitreTechniqueId);
        setIfPresent(fields, FIELD_MITRE_TACTIC, builder::mitreTactic);
        setIfPresent(fields, FIELD_ATTACK_CHAIN_ID, builder::attackChainId);
    }

    private void applyOptionalAlertFieldsFromObject(SecurityEvent.Builder builder, Map<Object, Object> body) {
        setIfPresentObj(body, FIELD_ALERT_SCORE, v -> builder.alertScore(Integer.parseInt(v)));
        setIfPresentObj(body, FIELD_ALERT_REASON, builder::alertReason);
        setIfPresentObj(body, FIELD_MITRE_TECHNIQUE_ID, builder::mitreTechniqueId);
        setIfPresentObj(body, FIELD_MITRE_TACTIC, builder::mitreTactic);
        setIfPresentObj(body, FIELD_ATTACK_CHAIN_ID, builder::attackChainId);
    }

    private void applyScoreBreakdown(SecurityEvent.Builder builder, Map<String, String> fields) {
        String scoreBreakdownJson = fields.get(FIELD_SCORE_BREAKDOWN);
        if (scoreBreakdownJson == null || scoreBreakdownJson.isEmpty()) {
            return;
        }
        try {
            Map<String, Integer> breakdown = objectMapper.readValue(scoreBreakdownJson, SCORE_BREAKDOWN_TYPE);
            builder.scoreBreakdown(breakdown);
        } catch (Exception e) {
            log.warn("Failed to deserialize score_breakdown: {}", e.getMessage());
        }
    }

    private void applyScoreBreakdownFromObject(SecurityEvent.Builder builder, Map<Object, Object> body) {
        String scoreBreakdownJson = str(body.get(FIELD_SCORE_BREAKDOWN));
        if (scoreBreakdownJson == null || scoreBreakdownJson.isEmpty()) {
            return;
        }
        try {
            Map<String, Integer> breakdown = objectMapper.readValue(scoreBreakdownJson, SCORE_BREAKDOWN_TYPE);
            builder.scoreBreakdown(breakdown);
        } catch (Exception e) {
            log.warn("Failed to deserialize score_breakdown: {}", e.getMessage());
        }
    }

    private static String str(Object value) {
        return value != null ? value.toString() : null;
    }

    private static void setIfPresent(
            Map<String, String> fields, String key, java.util.function.Consumer<String> setter) {
        String value = fields.get(key);
        if (value != null && !value.isEmpty()) {
            setter.accept(value);
        }
    }

    private static void setIfPresentObj(
            Map<Object, Object> body, String key, java.util.function.Consumer<String> setter) {
        String value = str(body.get(key));
        if (value != null && !value.isEmpty()) {
            setter.accept(value);
        }
    }
}
