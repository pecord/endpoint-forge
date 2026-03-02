package com.endpointsecurity.pipeline.pipeline.stage;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.time.Instant;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"ingest", "default"})
public class TimestampNormalizationStage implements PipelineStage {

    @Override
    public Optional<SecurityEvent> process(SecurityEvent event) {
        if (event.getTimestamp() == null) {
            event.setTimestamp(Instant.now());
        }
        // Truncate to millisecond precision for consistent ISO 8601 output
        Instant normalized = Instant.ofEpochMilli(event.getTimestamp().toEpochMilli());
        event.setTimestamp(normalized);
        return Optional.of(event);
    }

    @Override
    public String name() {
        return "TimestampNormalization";
    }
}
