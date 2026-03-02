package com.endpointsecurity.pipeline.ingestion;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class DeadLetterFileWriter {

    private static final Logger log = LoggerFactory.getLogger(DeadLetterFileWriter.class);

    private final Path deadLetterPath;
    private final JsonMapper jsonMapper;
    private final Counter deadLetterCounter;

    public DeadLetterFileWriter(
            @Value("${app.pipeline.dead-letter-file:data/dead-letter.jsonl}") String deadLetterFile,
            JsonMapper jsonMapper,
            MeterRegistry meterRegistry) {
        this.deadLetterPath = Path.of(deadLetterFile);
        this.jsonMapper = jsonMapper;
        this.deadLetterCounter = meterRegistry.counter("pipeline.dead.letter.written");
    }

    public synchronized void write(List<SecurityEvent> events) {
        if (events.isEmpty()) {
            return;
        }
        try {
            Path parent = deadLetterPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            StringBuilder sb = new StringBuilder();
            for (SecurityEvent event : events) {
                sb.append(jsonMapper.writeValueAsString(toRedactedRecord(event)))
                        .append('\n');
            }
            Files.writeString(
                    deadLetterPath,
                    sb.toString(),
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
            deadLetterCounter.increment(events.size());
            log.info("Wrote {} events to dead-letter file {}", events.size(), deadLetterPath);
        } catch (IOException e) {
            log.error(
                    "Failed to write {} events to dead-letter file {}: {}",
                    events.size(),
                    deadLetterPath,
                    e.getMessage());
        }
    }

    /** Emit only fields needed for replay/debugging; omit userId, processName, scoreBreakdown. */
    private static Map<String, Object> toRedactedRecord(SecurityEvent event) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("eventId", event.getEventId());
        record.put("timestamp", event.getTimestamp());
        record.put("endpointId", event.getEndpointId());
        record.put("eventType", event.getEventType());
        record.put("isAlert", event.isAlert());
        if (event.getAlertScore() != null) {
            record.put("alertScore", event.getAlertScore());
        }
        if (event.getAttackChainId() != null) {
            record.put("attackChainId", event.getAttackChainId());
        }
        return record;
    }
}
