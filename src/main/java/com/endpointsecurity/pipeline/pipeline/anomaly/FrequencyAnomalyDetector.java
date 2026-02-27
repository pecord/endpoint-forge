package com.endpointsecurity.pipeline.pipeline.anomaly;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sliding window frequency anomaly detector using Welford's online algorithm
 * for computing running mean and variance. Returns a z-score indicating how
 * anomalous the current event frequency is for a given endpoint+process pair.
 */
@Component
public class FrequencyAnomalyDetector implements AnomalyDetector {

    private final Map<String, WelfordStats> statsMap = new ConcurrentHashMap<>();

    @Override
    public void recordEvent(String endpointId, String processName) {
        String key = endpointId + ":" + processName;
        statsMap.computeIfAbsent(key, k -> new WelfordStats()).addObservation(1.0);

        // Also track endpoint-level frequency
        String endpointKey = endpointId + ":__all__";
        statsMap.computeIfAbsent(endpointKey, k -> new WelfordStats()).addObservation(1.0);
    }

    @Override
    public double getAnomalyScore(String endpointId, String processName) {
        String key = endpointId + ":" + processName;
        WelfordStats stats = statsMap.get(key);
        if (stats == null || stats.count < 5) {
            return 0.0; // Not enough data
        }
        // Z-score: how far the current count deviates from mean
        double stdDev = stats.getStdDev();
        if (stdDev < 0.001) return 0.0;
        return (stats.count - stats.getMean()) / stdDev;
    }

    /**
     * Welford's online algorithm for computing running mean and variance
     * in a single pass with numerical stability.
     */
    static class WelfordStats {
        long count = 0;
        double mean = 0.0;
        double m2 = 0.0;

        synchronized void addObservation(double value) {
            count++;
            double delta = value - mean;
            mean += delta / count;
            double delta2 = value - mean;
            m2 += delta * delta2;
        }

        double getMean() { return mean; }

        double getVariance() {
            return count < 2 ? 0.0 : m2 / (count - 1);
        }

        double getStdDev() {
            return Math.sqrt(getVariance());
        }
    }
}
