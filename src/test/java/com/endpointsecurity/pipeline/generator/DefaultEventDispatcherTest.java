package com.endpointsecurity.pipeline.generator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.ingestion.EventRouter;
import com.endpointsecurity.pipeline.pipeline.EventPipeline;
import com.endpointsecurity.pipeline.pipeline.output.EventFileWriter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DefaultEventDispatcherTest {

    @Mock
    private EventPipeline pipeline;

    @Mock
    private EventFileWriter fileWriter;

    @Mock
    private EventRouter eventRouter;

    private SimpleMeterRegistry meterRegistry;
    private DefaultEventDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        dispatcher = new DefaultEventDispatcher(pipeline, fileWriter, eventRouter, meterRegistry);
    }

    @Test
    void dispatchShouldProcessAndRouteEvents() {
        SecurityEvent raw = buildEvent(EventType.PROCESS_START, false);
        SecurityEvent processed = buildEvent(EventType.PROCESS_START, false);

        when(pipeline.process(raw)).thenReturn(Optional.of(processed));

        EventDispatcher.DispatchResult result = dispatcher.dispatch(List.of(raw));

        assertEquals(1, result.processed());
        assertEquals(0, result.filtered());
        assertEquals(0, result.dropped());
        verify(fileWriter).writeBatch(List.of(processed));
        verify(eventRouter).routeBatch(List.of(processed));
    }

    @Test
    void dispatchShouldCountFilteredEvents() {
        SecurityEvent raw = buildEvent(EventType.PROCESS_START, false);

        when(pipeline.process(raw)).thenReturn(Optional.empty());

        EventDispatcher.DispatchResult result = dispatcher.dispatch(List.of(raw));

        assertEquals(0, result.processed());
        assertEquals(1, result.filtered());
        verify(fileWriter, never()).writeBatch(any());
        verify(eventRouter, never()).routeBatch(any());
    }

    @Test
    void dispatchShouldAlwaysReturnZeroDropped() {
        SecurityEvent raw = buildEvent(EventType.PROCESS_START, false);
        SecurityEvent processed = buildEvent(EventType.PROCESS_START, false);

        when(pipeline.process(raw)).thenReturn(Optional.of(processed));

        EventDispatcher.DispatchResult result = dispatcher.dispatch(List.of(raw));

        assertEquals(0, result.dropped());
    }

    @Test
    void dispatchShouldRecordEventTypeMetrics() {
        SecurityEvent raw = buildEvent(EventType.FILE_ACCESS, false);
        SecurityEvent processed = buildEvent(EventType.FILE_ACCESS, false);

        when(pipeline.process(raw)).thenReturn(Optional.of(processed));

        dispatcher.dispatch(List.of(raw));

        assertEquals(
                1.0,
                meterRegistry
                        .find("pipeline.events.generated")
                        .tag("event_type", "file_access")
                        .counter()
                        .count());
    }

    @Test
    void dispatchShouldRecordAlertMetrics() {
        SecurityEvent raw = buildEvent(EventType.PROCESS_START, true);
        SecurityEvent processed = buildAlertEvent();

        when(pipeline.process(raw)).thenReturn(Optional.of(processed));

        dispatcher.dispatch(List.of(raw));

        assertEquals(1.0, meterRegistry.find("pipeline.events.alerts").counter().count());
    }

    @Test
    void dispatchShouldHandleMixedBatch() {
        SecurityEvent raw1 = buildEvent(EventType.PROCESS_START, false);
        SecurityEvent raw2 = buildEvent(EventType.FILE_ACCESS, false);
        SecurityEvent raw3 = buildEvent(EventType.NETWORK_CONNECTION, false);
        SecurityEvent processed1 = buildEvent(EventType.PROCESS_START, false);
        SecurityEvent processed3 = buildEvent(EventType.NETWORK_CONNECTION, false);

        when(pipeline.process(raw1)).thenReturn(Optional.of(processed1));
        when(pipeline.process(raw2)).thenReturn(Optional.empty()); // filtered
        when(pipeline.process(raw3)).thenReturn(Optional.of(processed3));

        EventDispatcher.DispatchResult result = dispatcher.dispatch(List.of(raw1, raw2, raw3));

        assertEquals(2, result.processed());
        assertEquals(1, result.filtered());
        assertEquals(0, result.dropped());
    }

    private SecurityEvent buildEvent(EventType type, boolean isAlert) {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId("ep-001")
                .eventType(type)
                .userId("user-001")
                .processName("test.exe")
                .isAlert(isAlert)
                .build();
    }

    private SecurityEvent buildAlertEvent() {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId("ep-001")
                .eventType(EventType.PROCESS_START)
                .userId("user-001")
                .processName("powershell.exe")
                .isAlert(true)
                .alertScore(85)
                .alertReason("Test alert")
                .build();
    }
}
