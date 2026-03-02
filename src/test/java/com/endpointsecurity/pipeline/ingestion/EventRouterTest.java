package com.endpointsecurity.pipeline.ingestion;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.persistence.mongo.document.AlertEventDocument;
import com.endpointsecurity.pipeline.persistence.mongo.repository.AlertEventRepository;
import com.endpointsecurity.pipeline.persistence.postgres.entity.SecurityEventEntity;
import com.endpointsecurity.pipeline.persistence.postgres.repository.SecurityEventRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EventRouterTest {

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
    void shouldRouteAlertEventToMongoOnly() {
        UUID eventId = UUID.randomUUID();
        Instant now = Instant.now();

        SecurityEvent event = SecurityEvent.builder()
                .eventId(eventId)
                .timestamp(now)
                .endpointId("ep-001")
                .eventType(EventType.PROCESS_START)
                .userId("user-1")
                .processName("mimikatz.exe")
                .isAlert(true)
                .alertScore(85)
                .alertReason("Credential dumping detected")
                .mitreTechniqueId("T1003.001")
                .mitreTactic("Credential Access")
                .attackChainId("chain-1")
                .scoreBreakdown(Map.of("processRarity", 20, "tacticSeverity", 25))
                .build();

        eventRouter.route(event);

        verify(pgRepository, never()).batchInsertIfAbsent(anyList());

        verify(alertRepository).insert(mongoCaptor.capture());
        assertEquals(1, mongoCaptor.getValue().size());
        assertEquals(eventId.toString(), mongoCaptor.getValue().get(0).getEventId());
    }

    @Test
    void shouldRouteNonAlertEventToPostgresOnly() {
        UUID eventId = UUID.randomUUID();
        Instant now = Instant.now();

        SecurityEvent event = SecurityEvent.builder()
                .eventId(eventId)
                .timestamp(now)
                .endpointId("ep-002")
                .eventType(EventType.FILE_ACCESS)
                .userId("user-2")
                .processName("notepad.exe")
                .isAlert(false)
                .build();

        when(pgRepository.batchInsertIfAbsent(anyList())).thenReturn(1);

        eventRouter.route(event);

        verify(alertRepository, never()).insert(mongoCaptor.capture());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<SecurityEventEntity>> pgCaptor = ArgumentCaptor.forClass(List.class);
        verify(pgRepository).batchInsertIfAbsent(pgCaptor.capture());
        assertEquals(1, pgCaptor.getValue().size());
        assertEquals("ep-002", pgCaptor.getValue().get(0).getEndpointId());
        assertEquals("file_access", pgCaptor.getValue().get(0).getEventType());
    }

    @Test
    void shouldNotThrowOnDuplicateNonAlertEvent() {
        SecurityEvent event = SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId("ep-003")
                .eventType(EventType.PROCESS_START)
                .userId("user-3")
                .processName("notepad.exe")
                .isAlert(false)
                .build();

        assertDoesNotThrow(() -> eventRouter.route(event));
    }

    @Test
    void shouldNotThrowOnDuplicateAlertEvent() {
        SecurityEvent event = SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId("ep-004")
                .eventType(EventType.PROCESS_START)
                .userId("user-4")
                .processName("powershell.exe")
                .isAlert(true)
                .alertScore(90)
                .alertReason("Test duplicate")
                .build();

        assertDoesNotThrow(() -> eventRouter.route(event));
    }
}
