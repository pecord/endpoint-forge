package com.endpointsecurity.pipeline.pipeline.anomaly;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Sliding window frequency anomaly detector using Welford's online algorithm
 * for computing running mean and variance of inter-arrival times.
 * Returns a z-score indicating how anomalous the current event timing is
 * for a given endpoint+process pair. A burst of events produces short
 * inter-arrival times that deviate from the mean.
 */
@Component
@Profile({"ingest", "default"})
public class FrequencyAnomalyDetector implements AnomalyDetector {

    private static final double MIN_STD_DEV = 0.001;
    private static final int MAX_TRACKED_KEYS = 50_000;
    private static final String ALL_PROCESSES = "__all__";

    private final Cache<EndpointProcessKey, WelfordStats> statsMap =
            Caffeine.newBuilder().maximumSize(MAX_TRACKED_KEYS).build();
    private final Cache<EndpointProcessKey, Long> lastSeenNanos =
            Caffeine.newBuilder().maximumSize(MAX_TRACKED_KEYS).build();
    private final Cache<String, EndpointProcessKey> endpointKeyCache =
            Caffeine.newBuilder().maximumSize(MAX_TRACKED_KEYS).build();

    private record EndpointProcessKey(String endpointId, String processName) {}

    @Override
    @SuppressWarnings("java:S2589") // ConcurrentMap.put() returns null on first insert; Sonar false positive
    public void recordEvent(String endpointId, String processName) {
        EndpointProcessKey key = new EndpointProcessKey(endpointId, processName);
        long now = System.nanoTime();
        Long previous = lastSeenNanos.asMap().put(key, now);
        if (previous != null) {
            double intervalMs = (now - previous) / 1_000_000.0;
            statsMap.get(key, k -> new WelfordStats()).addObservation(intervalMs);
        }

        // Also track endpoint-level frequency
        EndpointProcessKey endpointKey =
                endpointKeyCache.get(endpointId, id -> new EndpointProcessKey(id, ALL_PROCESSES));
        Long previousAll = lastSeenNanos.asMap().put(endpointKey, now);
        if (previousAll != null) {
            double intervalMs = (now - previousAll) / 1_000_000.0;
            statsMap.get(endpointKey, k -> new WelfordStats()).addObservation(intervalMs);
        }
    }

    @Override
    public double getAnomalyScore(String endpointId, String processName) {
        EndpointProcessKey key = new EndpointProcessKey(endpointId, processName);
        WelfordStats stats = statsMap.getIfPresent(key);
        if (stats == null || stats.getCount() < 5) {
            return 0.0; // Not enough data
        }
        double stdDev = stats.getStdDev();
        if (stdDev < MIN_STD_DEV) {
            return 0.0;
        }
        double zScore = (stats.getLatestObservation() - stats.getMean()) / stdDev;
        return Math.abs(zScore);
    }

    /**
     * Welford's online algorithm for computing running mean and variance
     * in a single pass with numerical stability.
     */
    static class WelfordStats {
        long count = 0;
        double mean = 0.0;
        double m2 = 0.0;
        double latestObservation = 0.0;

        synchronized void addObservation(double value) {
            count++;
            latestObservation = value;
            double delta = value - mean;
            mean += delta / count;
            double delta2 = value - mean;
            m2 += delta * delta2;
        }

        synchronized long getCount() {
            return count;
        }

        synchronized double getMean() {
            return mean;
        }

        synchronized double getLatestObservation() {
            return latestObservation;
        }

        synchronized double getVariance() {
            return count < 2 ? 0.0 : m2 / (count - 1);
        }

        synchronized double getStdDev() {
            return Math.sqrt(getVariance());
        }
    }
}
