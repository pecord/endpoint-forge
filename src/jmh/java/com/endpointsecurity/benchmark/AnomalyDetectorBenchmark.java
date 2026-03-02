package com.endpointsecurity.benchmark;

import com.endpointsecurity.pipeline.pipeline.anomaly.FrequencyAnomalyDetector;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;

@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 2, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class AnomalyDetectorBenchmark {

    @State(Scope.Benchmark)
    public static class SharedDetectorState {

        FrequencyAnomalyDetector detector;

        @Setup(Level.Trial)
        public void setup() {
            detector = new FrequencyAnomalyDetector();
        }
    }

    @State(Scope.Benchmark)
    public static class WarmDetectorState {

        FrequencyAnomalyDetector detector;

        @Setup(Level.Trial)
        public void setup() {
            detector = new FrequencyAnomalyDetector();
            // Pre-warm with 1000 events to build up statistics
            for (int i = 0; i < 1000; i++) {
                detector.recordEvent("endpoint-001", "chrome.exe");
            }
        }
    }

    @State(Scope.Thread)
    public static class ThreadLocalEndpointState {

        String endpointId;

        @Setup(Level.Trial)
        public void setup() {
            endpointId = "endpoint-thread-" + Thread.currentThread().threadId();
        }
    }

    @Benchmark
    public void recordEventSingleThread(SharedDetectorState state) {
        state.detector.recordEvent("endpoint-001", "chrome.exe");
    }

    @Benchmark
    @Threads(4)
    public void recordEventContended(SharedDetectorState state) {
        // Worst case: all threads hit same endpoint+process key → same WelfordStats lock
        state.detector.recordEvent("endpoint-001", "chrome.exe");
    }

    @Benchmark
    @Threads(4)
    public void recordEventDistributed(SharedDetectorState state, ThreadLocalEndpointState threadState) {
        // Best case: each thread uses a different endpoint → no lock contention
        state.detector.recordEvent(threadState.endpointId, "chrome.exe");
    }

    @Benchmark
    public void getAnomalyScoreAfterWarmup(WarmDetectorState state, Blackhole bh) {
        bh.consume(state.detector.getAnomalyScore("endpoint-001", "chrome.exe"));
    }
}
