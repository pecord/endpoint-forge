package com.endpointsecurity.pipeline.ingestion;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.persistence.mongo.document.AlertEventDocument;
import com.endpointsecurity.pipeline.persistence.mongo.repository.AlertEventRepository;
import com.endpointsecurity.pipeline.persistence.postgres.repository.SecurityEventRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EventRouterBatchTest {

    @Mock
    private SecurityEventRepository pgRepository;

    @Mock
    private AlertEventRepository alertRepository;

    @Mock
    private DeadLetterFileWriter deadLetterWriter;

    @Captor
    private ArgumentCaptor<List<AlertEventDocument>> mongoCaptor;

    private EventRouter eventRouter;
    private final EventMapper eventMapper = new EventMapper();

    @BeforeEach
    void setUp() {
        eventRouter = new EventRouter(
                pgRepository, alertRepository, eventMapper, new SimpleMeterRegistry(), deadLetterWriter);
    }

    @Test
    void shouldRouteNonAlertsToPgAndAlertsToMongo() {
        SecurityEvent nonAlert1 = buildEvent(false);
        SecurityEvent nonAlert2 = buildEvent(false);
        SecurityEvent alert1 = buildAlertEvent();

        eventRouter.routeBatch(List.of(nonAlert1, alert1, nonAlert2));

        verify(pgRepository).batchInsertIfAbsent(argThat(list -> list.size() == 2));
        verify(alertRepository).insert(mongoCaptor.capture());
        assertEquals(1, mongoCaptor.getValue().size());
    }

    @Test
    void shouldHandleEmptyBatch() {
        eventRouter.routeBatch(List.of());

        verify(pgRepository, never()).batchInsertIfAbsent(anyList());
        verify(alertRepository, never()).insert(mongoCaptor.capture());
    }

    @Test
    void shouldHandleAllNonAlertBatch() {
        SecurityEvent nonAlert1 = buildEvent(false);
        SecurityEvent nonAlert2 = buildEvent(false);

        eventRouter.routeBatch(List.of(nonAlert1, nonAlert2));

        verify(pgRepository).batchInsertIfAbsent(argThat(list -> list.size() == 2));
        verify(alertRepository, never()).insert(mongoCaptor.capture());
    }

    @Test
    void shouldHandleAllAlertBatch() {
        SecurityEvent alert1 = buildAlertEvent();
        SecurityEvent alert2 = buildAlertEvent();

        eventRouter.routeBatch(List.of(alert1, alert2));

        verify(pgRepository, never()).batchInsertIfAbsent(anyList());
        verify(alertRepository).insert(mongoCaptor.capture());
        assertEquals(2, mongoCaptor.getValue().size());
    }

    private SecurityEvent buildEvent(boolean isAlert) {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId("endpoint-001")
                .eventType(EventType.PROCESS_START)
                .userId("user-001")
                .processName("chrome.exe")
                .isAlert(isAlert)
                .build();
    }

    private SecurityEvent buildAlertEvent() {
        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId("endpoint-001")
                .eventType(EventType.PROCESS_START)
                .userId("user-001")
                .processName("powershell.exe")
                .isAlert(true)
                .alertScore(75)
                .alertReason("Test alert")
                .build();
    }
}
