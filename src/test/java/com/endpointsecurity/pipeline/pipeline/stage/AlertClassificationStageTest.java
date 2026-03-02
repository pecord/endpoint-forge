package com.endpointsecurity.pipeline.pipeline.stage;

import static org.junit.jupiter.api.Assertions.*;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AlertClassificationStageTest {

    private AlertClassificationStage stage;

    @BeforeEach
    void setUp() {
        stage = new AlertClassificationStage();
    }

    @Test
    void shouldClassifyEventWithAlertScoreAsAlert() {
        SecurityEvent event = SecurityEvent.builder()
                .timestamp(Instant.now())
                .endpointId("ep-1")
                .eventType(EventType.PROCESS_START)
                .userId("user-1")
                .processName("chrome.exe")
                .alertScore(75)
                .build();

        Optional<SecurityEvent> result = stage.process(event);

        assertTrue(result.isPresent());
        assertTrue(result.get().isAlert());
    }

    @Test
    void shouldClassifyEventWithoutAlertScoreAsNonAlert() {
        SecurityEvent event = SecurityEvent.builder()
                .timestamp(Instant.now())
                .endpointId("ep-1")
                .eventType(EventType.FILE_ACCESS)
                .userId("user-1")
                .processName("explorer.exe")
                .build();

        Optional<SecurityEvent> result = stage.process(event);

        assertTrue(result.isPresent());
        assertFalse(result.get().isAlert());
    }

    @Test
    void shouldClassifyEventWithZeroScoreAsNonAlert() {
        SecurityEvent event = SecurityEvent.builder()
                .timestamp(Instant.now())
                .endpointId("ep-1")
                .eventType(EventType.NETWORK_CONNECTION)
                .userId("user-1")
                .processName("firefox.exe")
                .alertScore(0)
                .build();

        Optional<SecurityEvent> result = stage.process(event);

        assertTrue(result.isPresent());
        assertFalse(result.get().isAlert());
    }

    @Test
    void shouldReturnCorrectStageName() {
        assertEquals("AlertClassification", stage.name());
    }

    @Test
    void shouldAlwaysReturnEvent() {
        SecurityEvent event = SecurityEvent.builder()
                .timestamp(Instant.now())
                .endpointId("ep-1")
                .eventType(EventType.PROCESS_START)
                .userId("user-1")
                .processName("test.exe")
                .build();

        // Stage never filters — it only sets is_alert flag
        assertTrue(stage.process(event).isPresent());
    }
}
