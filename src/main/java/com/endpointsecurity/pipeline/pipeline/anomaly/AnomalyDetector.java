package com.endpointsecurity.pipeline.pipeline.anomaly;

public interface AnomalyDetector {

    void recordEvent(String endpointId, String processName);

    double getAnomalyScore(String endpointId, String processName);
}
