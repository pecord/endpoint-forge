package com.endpointsecurity.pipeline.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class SecurityEvent {

    private UUID eventId;
    private Instant timestamp;
    private String endpointId;
    private EventType eventType;
    private String userId;
    private String processName;
    private boolean isAlert;
    private Integer alertScore;
    private String alertReason;
    private String mitreTechniqueId;
    private String mitreTactic;
    private String attackChainId;
    private Map<String, Integer> scoreBreakdown;

    private SecurityEvent() {}

    public static Builder builder() {
        return new Builder();
    }

    // Getters
    public UUID getEventId() {
        return eventId;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public String getEndpointId() {
        return endpointId;
    }

    public EventType getEventType() {
        return eventType;
    }

    public String getUserId() {
        return userId;
    }

    public String getProcessName() {
        return processName;
    }

    public boolean isAlert() {
        return isAlert;
    }

    public Integer getAlertScore() {
        return alertScore;
    }

    public String getAlertReason() {
        return alertReason;
    }

    public String getMitreTechniqueId() {
        return mitreTechniqueId;
    }

    public String getMitreTactic() {
        return mitreTactic;
    }

    public String getAttackChainId() {
        return attackChainId;
    }

    public Map<String, Integer> getScoreBreakdown() {
        return scoreBreakdown;
    }

    // Setters for pipeline mutation
    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }

    public void setAlert(boolean alert) {
        this.isAlert = alert;
    }

    public void setAlertScore(Integer alertScore) {
        this.alertScore = alertScore;
    }

    public void setAlertReason(String alertReason) {
        this.alertReason = alertReason;
    }

    public void setMitreTechniqueId(String mitreTechniqueId) {
        this.mitreTechniqueId = mitreTechniqueId;
    }

    public void setMitreTactic(String mitreTactic) {
        this.mitreTactic = mitreTactic;
    }

    public void setScoreBreakdown(Map<String, Integer> scoreBreakdown) {
        this.scoreBreakdown = scoreBreakdown;
    }

    public static class Builder {
        private final SecurityEvent event = new SecurityEvent();

        public Builder eventId(UUID eventId) {
            event.eventId = eventId;
            return this;
        }

        public Builder timestamp(Instant timestamp) {
            event.timestamp = timestamp;
            return this;
        }

        public Builder endpointId(String endpointId) {
            event.endpointId = endpointId;
            return this;
        }

        public Builder eventType(EventType eventType) {
            event.eventType = eventType;
            return this;
        }

        public Builder userId(String userId) {
            event.userId = userId;
            return this;
        }

        public Builder processName(String processName) {
            event.processName = processName;
            return this;
        }

        public Builder isAlert(boolean isAlert) {
            event.isAlert = isAlert;
            return this;
        }

        public Builder alertScore(Integer alertScore) {
            event.alertScore = alertScore;
            return this;
        }

        public Builder alertReason(String alertReason) {
            event.alertReason = alertReason;
            return this;
        }

        public Builder mitreTechniqueId(String id) {
            event.mitreTechniqueId = id;
            return this;
        }

        public Builder mitreTactic(String tactic) {
            event.mitreTactic = tactic;
            return this;
        }

        public Builder attackChainId(String chainId) {
            event.attackChainId = chainId;
            return this;
        }

        public Builder scoreBreakdown(Map<String, Integer> breakdown) {
            event.scoreBreakdown = breakdown;
            return this;
        }

        public SecurityEvent build() {
            if (event.eventId == null) {
                event.eventId = UUID.randomUUID();
            }
            return event;
        }
    }
}
