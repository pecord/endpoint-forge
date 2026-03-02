package com.endpointsecurity.pipeline.pipeline;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.pipeline.stage.PipelineStage;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class EventPipeline {

    private static final Logger log = LoggerFactory.getLogger(EventPipeline.class);
    private static final int TIMER_SAMPLE_RATE = 64;

    private final List<PipelineStage> stages;
    private final Counter processedCounter;
    private final Map<String, Counter> filteredCounters;
    private final Timer processingTimer;
    private final AtomicLong eventCount = new AtomicLong();

    public EventPipeline(List<PipelineStage> stages, MeterRegistry meterRegistry) {
        this.stages = stages;
        this.processedCounter = meterRegistry.counter("pipeline.events.processed");
        this.processingTimer = meterRegistry.timer("pipeline.processing.duration");
        this.filteredCounters = new LinkedHashMap<>();
        for (PipelineStage stage : stages) {
            filteredCounters.put(
                    stage.name(), meterRegistry.counter("pipeline.events.filtered", "stage", stage.name()));
        }
        log.info(
                "Pipeline initialized with {} stages: {}",
                stages.size(),
                stages.stream().map(PipelineStage::name).toList());
    }

    public Optional<SecurityEvent> process(SecurityEvent event) {
        boolean sample = (eventCount.incrementAndGet() & (TIMER_SAMPLE_RATE - 1)) == 0;
        if (sample) {
            return processingTimer.record(() -> processInternal(event));
        }
        return processInternal(event);
    }

    private Optional<SecurityEvent> processInternal(SecurityEvent event) {
        Optional<SecurityEvent> current = Optional.of(event);
        for (PipelineStage stage : stages) {
            current = stage.process(current.get());
            if (current.isEmpty()) {
                Counter filteredCounter = filteredCounters.get(stage.name());
                if (filteredCounter != null) {
                    filteredCounter.increment();
                }
                return Optional.empty();
            }
        }
        processedCounter.increment();
        return current;
    }
}
