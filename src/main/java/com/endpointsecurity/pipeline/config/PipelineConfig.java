package com.endpointsecurity.pipeline.config;

import com.endpointsecurity.pipeline.pipeline.EventPipeline;
import com.endpointsecurity.pipeline.pipeline.stage.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class PipelineConfig {

    @Bean
    public EventPipeline eventPipeline(
            TimestampNormalizationStage timestampStage,
            DenylistFilterStage denylistStage,
            AlertClassificationStage alertStage,
            AnomalyDetectionStage anomalyStage) {
        return new EventPipeline(List.of(timestampStage, denylistStage, alertStage, anomalyStage));
    }
}
