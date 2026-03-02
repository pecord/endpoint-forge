package com.endpointsecurity.pipeline.config;

import com.endpointsecurity.pipeline.pipeline.EventPipeline;
import com.endpointsecurity.pipeline.pipeline.stage.*;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile({"ingest", "default"})
public class PipelineConfig {

    @Bean
    public EventPipeline eventPipeline(
            TimestampNormalizationStage timestampStage,
            DenylistFilterStage denylistStage,
            AlertClassificationStage alertStage,
            AnomalyDetectionStage anomalyStage,
            MeterRegistry meterRegistry) {
        return new EventPipeline(List.of(timestampStage, denylistStage, alertStage, anomalyStage), meterRegistry);
    }
}
