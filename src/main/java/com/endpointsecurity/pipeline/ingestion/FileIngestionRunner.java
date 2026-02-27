package com.endpointsecurity.pipeline.ingestion;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Batch ingestion runner that reads the JSONL flat file from Part 1
 * and loads it into the relational and NoSQL stores (Part 2).
 * Runs once on startup before the real-time generator takes over.
 */
@Component
@Order(1)
public class FileIngestionRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(FileIngestionRunner.class);

    private final ObjectMapper objectMapper;
    private final EventRouter eventRouter;
    private final String outputFile;

    public FileIngestionRunner(ObjectMapper objectMapper, EventRouter eventRouter,
                               @Value("${app.pipeline.output-file:data/events.jsonl}") String outputFile) {
        this.objectMapper = objectMapper;
        this.eventRouter = eventRouter;
        this.outputFile = outputFile;
    }

    @Override
    public void run(String... args) throws Exception {
        Path path = Path.of(outputFile);
        if (!Files.exists(path) || Files.size(path) == 0) {
            log.info("No existing JSONL file found at {}. Skipping batch ingestion.", path);
            return;
        }

        log.info("Starting batch ingestion from {}", path);
        int ingested = 0;
        int errors = 0;

        try (BufferedReader reader = Files.newBufferedReader(path)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                try {
                    SecurityEvent event = parseLine(line);
                    eventRouter.route(event);
                    ingested++;
                } catch (Exception e) {
                    errors++;
                    if (errors <= 5) {
                        log.warn("Failed to parse JSONL line: {}", e.getMessage());
                    }
                }
            }
        }

        log.info("Batch ingestion complete: {} events ingested, {} errors", ingested, errors);

        // Clear the file after ingestion to avoid re-ingesting on next restart
        Files.write(path, new byte[0]);
        log.info("Cleared JSONL file after batch ingestion");
    }

    private SecurityEvent parseLine(String line) throws Exception {
        JsonNode node = objectMapper.readTree(line);

        SecurityEvent.Builder builder = SecurityEvent.builder()
                .eventId(UUID.fromString(node.get("event_id").asText()))
                .timestamp(Instant.parse(node.get("timestamp").asText()))
                .endpointId(node.get("endpoint_id").asText())
                .eventType(EventType.fromValue(node.get("event_type").asText()))
                .userId(node.get("user_id").asText())
                .processName(node.get("process_name").asText())
                .isAlert(node.get("is_alert").asBoolean());

        if (node.has("alert_score") && !node.get("alert_score").isNull()) {
            builder.alertScore(node.get("alert_score").asInt());
        }
        if (node.has("alert_reason")) {
            builder.alertReason(node.get("alert_reason").asText());
        }
        if (node.has("mitre_technique_id")) {
            builder.mitreTechniqueId(node.get("mitre_technique_id").asText());
        }
        if (node.has("mitre_tactic")) {
            builder.mitreTactic(node.get("mitre_tactic").asText());
        }
        if (node.has("attack_chain_id")) {
            builder.attackChainId(node.get("attack_chain_id").asText());
        }
        if (node.has("score_breakdown")) {
            Map<String, Integer> breakdown = new HashMap<>();
            node.get("score_breakdown").fields().forEachRemaining(
                    entry -> breakdown.put(entry.getKey(), entry.getValue().asInt()));
            builder.scoreBreakdown(breakdown);
        }

        return builder.build();
    }
}
