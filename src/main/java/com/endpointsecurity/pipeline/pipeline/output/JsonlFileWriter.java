package com.endpointsecurity.pipeline.pipeline.output;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class JsonlFileWriter {

    private static final Logger log = LoggerFactory.getLogger(JsonlFileWriter.class);

    private final ObjectMapper objectMapper;
    private final Path outputPath;
    private BufferedWriter writer;

    public JsonlFileWriter(ObjectMapper objectMapper,
                           @Value("${app.pipeline.output-file:data/events.jsonl}") String outputFile) {
        this.objectMapper = objectMapper;
        this.outputPath = Path.of(outputFile);
    }

    @PostConstruct
    public void init() throws IOException {
        Files.createDirectories(outputPath.getParent());
        writer = Files.newBufferedWriter(outputPath,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        log.info("JSONL writer initialized: {}", outputPath.toAbsolutePath());
    }

    public synchronized void write(SecurityEvent event) {
        try {
            Map<String, Object> record = new LinkedHashMap<>();
            record.put("event_id", event.getEventId().toString());
            record.put("timestamp", event.getTimestamp().toString());
            record.put("endpoint_id", event.getEndpointId());
            record.put("event_type", event.getEventType().getValue());
            record.put("user_id", event.getUserId());
            record.put("process_name", event.getProcessName());
            record.put("is_alert", event.isAlert());

            if (event.isAlert()) {
                record.put("alert_score", event.getAlertScore());
                record.put("alert_reason", event.getAlertReason());
                if (event.getMitreTechniqueId() != null) {
                    record.put("mitre_technique_id", event.getMitreTechniqueId());
                    record.put("mitre_tactic", event.getMitreTactic());
                }
                if (event.getAttackChainId() != null) {
                    record.put("attack_chain_id", event.getAttackChainId());
                }
                if (event.getScoreBreakdown() != null) {
                    record.put("score_breakdown", event.getScoreBreakdown());
                }
            }

            writer.write(objectMapper.writeValueAsString(record));
            writer.newLine();
            writer.flush();
        } catch (IOException e) {
            log.error("Failed to write event to JSONL file", e);
        }
    }
}
