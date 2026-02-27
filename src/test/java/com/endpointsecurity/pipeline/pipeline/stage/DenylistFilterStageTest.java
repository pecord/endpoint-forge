package com.endpointsecurity.pipeline.pipeline.stage;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DenylistFilterStageTest {

    private final DenylistFilterStage stage = new DenylistFilterStage(
            List.of("system_idle_process", "svchost.exe"));

    @Test
    void shouldFilterDenylistedProcess() {
        SecurityEvent event = buildEvent("svchost.exe");
        Optional<SecurityEvent> result = stage.process(event);
        assertTrue(result.isEmpty(), "Denylisted process should be filtered out");
    }

    @Test
    void shouldFilterCaseInsensitive() {
        SecurityEvent event = buildEvent("SVCHOST.EXE");
        Optional<SecurityEvent> result = stage.process(event);
        assertTrue(result.isEmpty(), "Should filter regardless of case");
    }

    @Test
    void shouldPassNonDenylistedProcess() {
        SecurityEvent event = buildEvent("chrome.exe");
        Optional<SecurityEvent> result = stage.process(event);
        assertTrue(result.isPresent(), "Non-denylisted process should pass through");
        assertEquals("chrome.exe", result.get().getProcessName());
    }

    @Test
    void shouldFilterSystemIdleProcess() {
        SecurityEvent event = buildEvent("system_idle_process");
        Optional<SecurityEvent> result = stage.process(event);
        assertTrue(result.isEmpty());
    }

    private SecurityEvent buildEvent(String processName) {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId(UUID.randomUUID().toString())
                .eventType(EventType.PROCESS_START)
                .userId("user-001")
                .processName(processName)
                .build();
    }
}
