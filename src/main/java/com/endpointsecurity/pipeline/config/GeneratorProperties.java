package com.endpointsecurity.pipeline.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConfigurationProperties(prefix = "app.generator")
public class GeneratorProperties {

    private int endpointCount = 5;
    private int eventsPerBatch = 10;
    private long batchIntervalMs = 2000;
    private int alertPercentage = 3;

    public int getEndpointCount() { return endpointCount; }
    public void setEndpointCount(int endpointCount) { this.endpointCount = endpointCount; }
    public int getEventsPerBatch() { return eventsPerBatch; }
    public void setEventsPerBatch(int eventsPerBatch) { this.eventsPerBatch = eventsPerBatch; }
    public long getBatchIntervalMs() { return batchIntervalMs; }
    public void setBatchIntervalMs(long batchIntervalMs) { this.batchIntervalMs = batchIntervalMs; }
    public int getAlertPercentage() { return alertPercentage; }
    public void setAlertPercentage(int alertPercentage) { this.alertPercentage = alertPercentage; }
}
