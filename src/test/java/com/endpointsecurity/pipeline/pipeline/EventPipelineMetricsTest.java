package com.endpointsecurity.pipeline.pipeline;

import static org.junit.jupiter.api.Assertions.*;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.pipeline.stage.DenylistFilterStage;
import com.endpointsecurity.pipeline.pipeline.stage.TimestampNormalizationStage;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EventPipelineMetricsTest {

    private SimpleMeterRegistry meterRegistry;
    private EventPipeline pipeline;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        TimestampNormalizationStage timestampStage = new TimestampNormalizationStage();
        DenylistFilterStage denylistStage = new DenylistFilterStage(List.of("svchost.exe", "system_idle_process"));
        pipeline = new EventPipeline(List.of(timestampStage, denylistStage), meterRegistry);
    }

    @Test
    void shouldIncrementProcessedCounterForPassingEvents() {
        SecurityEvent event = buildEvent("chrome.exe");

        Optional<SecurityEvent> result = pipeline.process(event);

        assertTrue(result.isPresent());
        Counter processedCounter =
                meterRegistry.find("pipeline.events.processed").counter();
        assertNotNull(processedCounter);
        assertEquals(1.0, processedCounter.count());
    }

    @Test
    void shouldIncrementFilteredCounterWithCorrectStageTag() {
        SecurityEvent event = buildEvent("svchost.exe");

        Optional<SecurityEvent> result = pipeline.process(event);

        assertTrue(result.isEmpty());
        Counter filteredCounter = meterRegistry
                .find("pipeline.events.filtered")
                .tag("stage", "DenylistFilter")
                .counter();
        assertNotNull(filteredCounter);
        assertEquals(1.0, filteredCounter.count());

        Counter processedCounter =
                meterRegistry.find("pipeline.events.processed").counter();
        assertNotNull(processedCounter);
        assertEquals(0.0, processedCounter.count());
    }

    @Test
    void shouldTrackMultipleEventsCorrectly() {
        pipeline.process(buildEvent("chrome.exe"));
        pipeline.process(buildEvent("svchost.exe"));
        pipeline.process(buildEvent("notepad.exe"));
        pipeline.process(buildEvent("system_idle_process"));

        Counter processedCounter =
                meterRegistry.find("pipeline.events.processed").counter();
        assertNotNull(processedCounter);
        assertEquals(2.0, processedCounter.count());

        Counter filteredCounter = meterRegistry
                .find("pipeline.events.filtered")
                .tag("stage", "DenylistFilter")
                .counter();
        assertNotNull(filteredCounter);
        assertEquals(2.0, filteredCounter.count());
    }

    private SecurityEvent buildEvent(String processName) {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId("endpoint-001")
                .eventType(EventType.PROCESS_START)
                .userId("user-001")
                .processName(processName)
                .isAlert(false)
                .build();
    }
}
