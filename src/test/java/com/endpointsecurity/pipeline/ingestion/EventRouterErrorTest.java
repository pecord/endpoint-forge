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
class EventRouterErrorTest {

    @Mock
    private SecurityEventRepository pgRepository;

    @Mock
    private AlertEventRepository alertRepository;

    @Mock
    private DeadLetterFileWriter deadLetterWriter;

    @Captor
    private ArgumentCaptor<List<AlertEventDocument>> mongoCaptor;

    private EventRouter eventRouter;
    private SimpleMeterRegistry meterRegistry;
    private final EventMapper eventMapper = new EventMapper();

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        eventRouter = new EventRouter(pgRepository, alertRepository, eventMapper, meterRegistry, deadLetterWriter);
    }

    @Test
    void routeNonAlertShouldThrowOnPgError() {
        SecurityEvent event = buildEvent(false);
        when(pgRepository.batchInsertIfAbsent(anyList())).thenThrow(new RuntimeException("connection refused"));

        assertThrows(RuntimeException.class, () -> eventRouter.route(event));

        double errors = meterRegistry
                .find("ingestion.db.errors")
                .tag("target", "postgres")
                .counter()
                .count();
        assertEquals(1.0, errors);
    }

    @Test
    void routeAlertShouldDeadLetterOnMongoFailure() {
        SecurityEvent event = buildEvent(true);
        when(alertRepository.insert(anyList())).thenThrow(new RuntimeException("mongo down"));

        eventRouter.route(event);

        verify(deadLetterWriter).write(List.of(event));
        double errors = meterRegistry
                .find("ingestion.db.errors")
                .tag("target", "mongodb")
                .counter()
                .count();
        assertEquals(1.0, errors);
    }

    @Test
    void routeBatchShouldSendNonAlertsToPgAndAlertsToMongo() {
        SecurityEvent nonAlert = buildEvent(false);
        SecurityEvent alert = buildEvent(true);

        eventRouter.routeBatch(List.of(nonAlert, alert));

        verify(pgRepository).batchInsertIfAbsent(argThat(list -> list.size() == 1));
        verify(alertRepository).insert(mongoCaptor.capture());
        assertEquals(1, mongoCaptor.getValue().size());
    }

    @Test
    void routeBatchShouldSkipEmptyList() {
        eventRouter.routeBatch(List.of());

        verifyNoInteractions(pgRepository);
        verifyNoInteractions(alertRepository);
    }

    @Test
    void savePgBatchShouldThrowOnDbError() {
        SecurityEvent event = buildEvent(false);
        List<SecurityEvent> batch = List.of(event);

        when(pgRepository.batchInsertIfAbsent(anyList())).thenThrow(new RuntimeException("pg down"));

        assertThrows(RuntimeException.class, () -> eventRouter.routeBatch(batch));

        double errors = meterRegistry
                .find("ingestion.db.errors")
                .tag("target", "postgres")
                .counter()
                .count();
        assertEquals(1.0, errors);
    }

    @Test
    void saveAlertsBatchShouldDeadLetterOnMongoError() {
        SecurityEvent event = buildEvent(true);
        List<SecurityEvent> batch = List.of(event);

        when(alertRepository.insert(anyList())).thenThrow(new RuntimeException("mongo down"));

        eventRouter.routeBatch(batch);

        verify(deadLetterWriter).write(batch);
        double errors = meterRegistry
                .find("ingestion.db.errors")
                .tag("target", "mongodb")
                .counter()
                .count();
        assertEquals(1.0, errors);
    }

    private SecurityEvent buildEvent(boolean isAlert) {
        SecurityEvent.Builder builder = SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId("ep-1")
                .eventType(EventType.PROCESS_START)
                .userId("user-1")
                .processName("chrome.exe")
                .isAlert(isAlert);
        if (isAlert) {
            builder.alertScore(75).alertReason("test alert");
        }
        return builder.build();
    }
}
