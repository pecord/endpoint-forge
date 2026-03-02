package com.endpointsecurity.pipeline.pipeline.output;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "app.pipeline.output-format", havingValue = "jsonl", matchIfMissing = true)
@Profile({"ingest", "default"})
public class JsonlFileReader implements EventFileReader {

    private final JsonMapper objectMapper;
    private final SecurityEventRecordMapper mapper;

    public JsonlFileReader(JsonMapper objectMapper, SecurityEventRecordMapper mapper) {
        this.objectMapper = objectMapper;
        this.mapper = mapper;
    }

    @Override
    public SecurityEvent parseLine(String line) {
        try {
            JsonNode node = objectMapper.readTree(line);
            Map<String, String> fields = new LinkedHashMap<>();

            fields.put("event_id", node.get("event_id").stringValue());
            fields.put("timestamp", node.get("timestamp").stringValue());
            fields.put("endpoint_id", node.get("endpoint_id").stringValue());
            fields.put("event_type", node.get("event_type").stringValue());
            fields.put("user_id", node.get("user_id").stringValue());
            fields.put("process_name", node.get("process_name").stringValue());
            fields.put("is_alert", String.valueOf(node.get("is_alert").booleanValue()));

            putIfPresent(fields, node, "alert_score");
            putIfPresent(fields, node, "alert_reason");
            putIfPresent(fields, node, "mitre_technique_id");
            putIfPresent(fields, node, "mitre_tactic");
            putIfPresent(fields, node, "attack_chain_id");

            if (node.has(SecurityEventRecordMapper.FIELD_SCORE_BREAKDOWN)
                    && !node.get(SecurityEventRecordMapper.FIELD_SCORE_BREAKDOWN)
                            .isNull()) {
                fields.put(
                        SecurityEventRecordMapper.FIELD_SCORE_BREAKDOWN,
                        objectMapper.writeValueAsString(node.get(SecurityEventRecordMapper.FIELD_SCORE_BREAKDOWN)));
            }

            return mapper.fromRecord(fields);
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse JSONL line: " + e.getMessage(), e);
        }
    }

    private void putIfPresent(Map<String, String> fields, JsonNode node, String key) {
        if (node.has(key) && !node.get(key).isNull()) {
            fields.put(
                    key,
                    node.get(key).isNumber()
                            ? String.valueOf(node.get(key).intValue())
                            : node.get(key).stringValue());
        }
    }

    @Override
    public String formatName() {
        return "jsonl";
    }
}
