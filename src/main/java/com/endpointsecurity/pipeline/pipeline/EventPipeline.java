package com.endpointsecurity.pipeline.pipeline;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.pipeline.stage.PipelineStage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

public class EventPipeline {

    private static final Logger log = LoggerFactory.getLogger(EventPipeline.class);
    private final List<PipelineStage> stages;

    public EventPipeline(List<PipelineStage> stages) {
        this.stages = stages;
        log.info("Pipeline initialized with {} stages: {}",
                stages.size(), stages.stream().map(PipelineStage::name).toList());
    }

    public Optional<SecurityEvent> process(SecurityEvent event) {
        Optional<SecurityEvent> current = Optional.of(event);
        for (PipelineStage stage : stages) {
            if (current.isEmpty()) {
                return Optional.empty();
            }
            current = stage.process(current.get());
        }
        return current;
    }
}
