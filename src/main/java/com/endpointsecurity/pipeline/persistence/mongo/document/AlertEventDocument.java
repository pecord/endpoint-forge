package com.endpointsecurity.pipeline.persistence.mongo.document;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.IndexDirection;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

@Document(collection = "alerts")
@CompoundIndexes({
        @CompoundIndex(name = "endpoint_score_idx", def = "{'endpointId': 1, 'alertScore': -1}"),
        @CompoundIndex(name = "attack_chain_idx", def = "{'attackChainId': 1}")
})
public class AlertEventDocument {

    @Id
    private String id;

    private String eventId;

    @Indexed(direction = IndexDirection.DESCENDING)
    private Instant timestamp;

    private String endpointId;
    private String eventType;
    private String userId;
    private String processName;
    private boolean isAlert = true;
    private int alertScore;
    private String alertReason;
    private String mitreTechniqueId;
    private String mitreTactic;
    private String attackChainId;
    private Map<String, Integer> scoreBreakdown;

    // Getters and setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }
    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }
    public String getEndpointId() { return endpointId; }
    public void setEndpointId(String endpointId) { this.endpointId = endpointId; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getProcessName() { return processName; }
    public void setProcessName(String processName) { this.processName = processName; }
    public boolean isAlert() { return isAlert; }
    public void setAlert(boolean alert) { isAlert = alert; }
    public int getAlertScore() { return alertScore; }
    public void setAlertScore(int alertScore) { this.alertScore = alertScore; }
    public String getAlertReason() { return alertReason; }
    public void setAlertReason(String alertReason) { this.alertReason = alertReason; }
    public String getMitreTechniqueId() { return mitreTechniqueId; }
    public void setMitreTechniqueId(String mitreTechniqueId) { this.mitreTechniqueId = mitreTechniqueId; }
    public String getMitreTactic() { return mitreTactic; }
    public void setMitreTactic(String mitreTactic) { this.mitreTactic = mitreTactic; }
    public String getAttackChainId() { return attackChainId; }
    public void setAttackChainId(String attackChainId) { this.attackChainId = attackChainId; }
    public Map<String, Integer> getScoreBreakdown() { return scoreBreakdown; }
    public void setScoreBreakdown(Map<String, Integer> scoreBreakdown) { this.scoreBreakdown = scoreBreakdown; }
}
