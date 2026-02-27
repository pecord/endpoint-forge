package com.endpointsecurity.pipeline.service;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class EventStreamService {

    private static final Logger log = LoggerFactory.getLogger(EventStreamService.class);
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final ObjectMapper objectMapper;

    public EventStreamService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(Long.MAX_VALUE);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        log.debug("New SSE subscriber, total: {}", emitters.size());
        return emitter;
    }

    public void broadcast(SecurityEvent event) {
        if (emitters.isEmpty()) return;

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("eventId", event.getEventId().toString());
        data.put("timestamp", event.getTimestamp().toString());
        data.put("endpointId", event.getEndpointId());
        data.put("eventType", event.getEventType().getValue());
        data.put("processName", event.getProcessName());
        data.put("isAlert", event.isAlert());
        if (event.isAlert()) {
            data.put("alertScore", event.getAlertScore());
            data.put("alertReason", event.getAlertReason());
        }

        String json;
        try {
            json = objectMapper.writeValueAsString(data);
        } catch (IOException e) {
            log.error("Failed to serialize event for SSE", e);
            return;
        }

        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .name(event.isAlert() ? "alert" : "event")
                        .data(json));
            } catch (IOException e) {
                emitters.remove(emitter);
            }
        }
    }
}
