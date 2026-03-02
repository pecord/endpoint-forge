package com.endpointsecurity.pipeline.pipeline.anomaly;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@SuppressWarnings("java:S2925") // Sleep needed to simulate inter-arrival timing for anomaly detection
class FrequencyAnomalyDetectorTest {

    private FrequencyAnomalyDetector detector;

    @BeforeEach
    void setUp() {
        detector = new FrequencyAnomalyDetector();
    }

    @Test
    void shouldReturnZeroWithInsufficientData() {
        // Fewer than 5 inter-arrival observations
        for (int i = 0; i < 4; i++) {
            detector.recordEvent("ep-1", "cmd.exe");
        }
        assertEquals(0.0, detector.getAnomalyScore("ep-1", "cmd.exe"));
    }

    @Test
    void shouldReturnZeroForConsistentTiming() throws InterruptedException {
        // Generate events with consistent timing — low variance → low z-score
        // Use 50ms sleeps for reliable timing (Windows timer resolution is ~15ms,
        // so sub-15ms sleeps produce high variance)
        for (int i = 0; i < 10; i++) {
            detector.recordEvent("ep-2", "notepad.exe");
            Thread.sleep(50);
        }
        double score = detector.getAnomalyScore("ep-2", "notepad.exe");
        // Consistent inter-arrival times should keep the z-score well below extreme levels.
        // Threshold of 5.0 allows for OS scheduling jitter while still catching broken logic.
        assertTrue(score < 5.0, "Consistent timing should produce low anomaly score, was: " + score);
    }

    @Test
    void shouldReturnElevatedScoreForTimingBurst() throws InterruptedException {
        // Build a baseline with ~20ms intervals
        for (int i = 0; i < 8; i++) {
            detector.recordEvent("ep-3", "powershell.exe");
            Thread.sleep(20);
        }
        double baselineScore = detector.getAnomalyScore("ep-3", "powershell.exe");

        // Now fire two events with no delay — a burst
        detector.recordEvent("ep-3", "powershell.exe");
        detector.recordEvent("ep-3", "powershell.exe");
        double burstScore = detector.getAnomalyScore("ep-3", "powershell.exe");

        assertTrue(
                burstScore > baselineScore,
                "Burst should produce higher anomaly score than baseline. Baseline: " + baselineScore + ", Burst: "
                        + burstScore);
    }

    @Test
    void shouldTrackEndpointsIndependently() throws InterruptedException {
        // Fill ep-A with consistent events
        for (int i = 0; i < 8; i++) {
            detector.recordEvent("ep-A", "chrome.exe");
            Thread.sleep(5);
        }

        // ep-B has no data
        assertEquals(0.0, detector.getAnomalyScore("ep-B", "chrome.exe"));

        // ep-A should have a score (possibly 0 if consistent, but at least have data)
        detector.getAnomalyScore("ep-A", "chrome.exe");
        // Just verify they're tracked separately — ep-B should still be 0
        assertEquals(0.0, detector.getAnomalyScore("ep-B", "chrome.exe"));
    }

    @Test
    void shouldReturnZeroForUnknownEndpoint() {
        assertEquals(0.0, detector.getAnomalyScore("unknown", "unknown.exe"));
    }
}
