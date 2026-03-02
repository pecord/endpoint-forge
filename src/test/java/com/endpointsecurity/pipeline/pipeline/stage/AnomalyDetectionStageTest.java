package com.endpointsecurity.pipeline.pipeline.stage;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.pipeline.anomaly.AnomalyDetector;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AnomalyDetectionStageTest {

    @Mock
    private AnomalyDetector anomalyDetector;

    private AnomalyDetectionStage stage;

    @BeforeEach
    void setUp() {
        stage = new AnomalyDetectionStage(anomalyDetector);
    }

    @Test
    void shouldRecordEventAndPassThrough() {
        SecurityEvent event = SecurityEvent.builder()
                .timestamp(Instant.now())
                .endpointId("ep-1")
                .eventType(EventType.PROCESS_START)
                .userId("user-1")
                .processName("chrome.exe")
                .build();

        Optional<SecurityEvent> result = stage.process(event);

        assertTrue(result.isPresent());
        assertSame(event, result.get());
        verify(anomalyDetector).recordEvent("ep-1", "chrome.exe");
    }

    @Test
    void shouldReturnCorrectStageName() {
        assertEquals("AnomalyDetection", stage.name());
    }

    @Test
    void shouldAlwaysReturnEvent() {
        SecurityEvent event = SecurityEvent.builder()
                .timestamp(Instant.now())
                .endpointId("ep-2")
                .eventType(EventType.NETWORK_CONNECTION)
                .userId("user-2")
                .processName("powershell.exe")
                .build();

        // Stage never filters — only records for frequency tracking
        assertTrue(stage.process(event).isPresent());
        verify(anomalyDetector).recordEvent("ep-2", "powershell.exe");
    }
}
