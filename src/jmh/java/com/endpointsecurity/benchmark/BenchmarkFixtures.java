package com.endpointsecurity.benchmark;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class BenchmarkFixtures {

    private static final EventType[] EVENT_TYPES = EventType.values();
    private static final String[] PROCESS_NAMES = {"chrome.exe", "firefox.exe", "notepad.exe", "code.exe", "java.exe"};

    private BenchmarkFixtures() {}

    public static SecurityEvent nonAlertEvent() {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId("endpoint-001")
                .eventType(EventType.PROCESS_START)
                .userId("user-001")
                .processName("chrome.exe")
                .isAlert(false)
                .build();
    }

    public static SecurityEvent alertEvent() {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId("endpoint-001")
                .eventType(EventType.PROCESS_START)
                .userId("user-001")
                .processName("chrome.exe")
                .isAlert(true)
                .alertScore(75)
                .alertReason("Suspicious process behavior detected")
                .mitreTechniqueId("T1059.001")
                .mitreTactic("execution")
                .scoreBreakdown(Map.of("frequency", 30, "reputation", 25, "behavior", 20))
                .build();
    }

    public static SecurityEvent nonAlertEventForEndpoint(String endpointId) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId(endpointId)
                .eventType(EVENT_TYPES[rng.nextInt(EVENT_TYPES.length)])
                .userId("user-" + rng.nextInt(100))
                .processName(PROCESS_NAMES[rng.nextInt(PROCESS_NAMES.length)])
                .isAlert(false)
                .build();
    }

    public static List<SecurityEvent> nonAlertEvents(int n) {
        List<SecurityEvent> events = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            events.add(nonAlertEvent());
        }
        return events;
    }

    public static List<SecurityEvent> alertEvents(int n) {
        List<SecurityEvent> events = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            events.add(alertEvent());
        }
        return events;
    }

    public static List<SecurityEvent> mixedEvents(int n, double alertPct) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        List<SecurityEvent> events = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            if (rng.nextDouble() < alertPct) {
                events.add(alertEvent());
            } else {
                events.add(nonAlertEvent());
            }
        }
        return events;
    }

    public static List<SecurityEvent> eventsForEndpoints(int eventCount, int endpointCount) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        List<SecurityEvent> events = new ArrayList<>(eventCount);
        for (int i = 0; i < eventCount; i++) {
            String endpointId = "endpoint-" + String.format("%03d", rng.nextInt(endpointCount));
            events.add(nonAlertEventForEndpoint(endpointId));
        }
        return events;
    }

    public static List<SecurityEvent> highCardinalityEvents(int eventCount) {
        List<SecurityEvent> events = new ArrayList<>(eventCount);
        for (int i = 0; i < eventCount; i++) {
            String endpointId = "endpoint-" + String.format("%03d", i);
            String processName = "proc-" + i + ".exe";
            events.add(SecurityEvent.builder()
                    .eventId(UUID.randomUUID())
                    .timestamp(Instant.now())
                    .endpointId(endpointId)
                    .eventType(EVENT_TYPES[i % EVENT_TYPES.length])
                    .userId("user-" + i)
                    .processName(processName)
                    .isAlert(false)
                    .build());
        }
        return events;
    }
}
