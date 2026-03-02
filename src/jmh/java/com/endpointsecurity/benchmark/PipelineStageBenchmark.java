package com.endpointsecurity.benchmark;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.pipeline.EventPipeline;
import com.endpointsecurity.pipeline.pipeline.anomaly.FrequencyAnomalyDetector;
import com.endpointsecurity.pipeline.pipeline.stage.AlertClassificationStage;
import com.endpointsecurity.pipeline.pipeline.stage.AnomalyDetectionStage;
import com.endpointsecurity.pipeline.pipeline.stage.DenylistFilterStage;
import com.endpointsecurity.pipeline.pipeline.stage.PipelineStage;
import com.endpointsecurity.pipeline.pipeline.stage.TimestampNormalizationStage;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;

@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 2, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class PipelineStageBenchmark {

    @State(Scope.Benchmark)
    public static class PipelineState {

        EventPipeline pipeline;
        FrequencyAnomalyDetector anomalyDetector;
        SecurityEvent singleEvent;
        List<SecurityEvent> batchEvents;

        @Setup(Level.Trial)
        public void setup() {
            anomalyDetector = new FrequencyAnomalyDetector();
            List<PipelineStage> stages = List.of(
                    new TimestampNormalizationStage(),
                    new DenylistFilterStage(List.of("system_idle_process", "svchost.exe")),
                    new AlertClassificationStage(),
                    new AnomalyDetectionStage(anomalyDetector));
            pipeline = new EventPipeline(stages, new SimpleMeterRegistry());
        }

        @Setup(Level.Invocation)
        public void refreshEvents() {
            singleEvent = BenchmarkFixtures.nonAlertEvent();
            batchEvents = BenchmarkFixtures.nonAlertEvents(200);
        }
    }

    @Benchmark
    public void pipelineProcessSingle(PipelineState state, Blackhole bh) {
        bh.consume(state.pipeline.process(state.singleEvent));
    }

    @Benchmark
    public void pipelineProcessBatch(PipelineState state, Blackhole bh) {
        for (SecurityEvent event : state.batchEvents) {
            bh.consume(state.pipeline.process(event));
        }
    }

    @Benchmark
    @Threads(4)
    public void anomalyDetectorContention(PipelineState state, Blackhole bh) {
        bh.consume(state.pipeline.process(state.singleEvent));
    }
}
