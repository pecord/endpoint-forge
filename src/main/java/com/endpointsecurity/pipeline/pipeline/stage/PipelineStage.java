package com.endpointsecurity.pipeline.pipeline.stage;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;

import java.util.Optional;

public interface PipelineStage {

    Optional<SecurityEvent> process(SecurityEvent event);

    String name();
}
