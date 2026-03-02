package com.endpointsecurity.pipeline.persistence.postgres.repository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.endpointsecurity.pipeline.persistence.postgres.entity.SecurityEventEntity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class SecurityEventRepositoryCustomImplTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private SecurityEventRepositoryCustomImpl repository;

    @BeforeEach
    void setUp() {
        repository = new SecurityEventRepositoryCustomImpl(jdbcTemplate);
    }

    @Test
    void batchInsertShouldReturnZeroForEmptyList() {
        int result = repository.batchInsertIfAbsent(List.of());
        assertEquals(0, result);
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void batchInsertShouldBuildCorrectSqlForSingleEntity() {
        SecurityEventEntity entity = buildEntity();
        doReturn(1).when(jdbcTemplate).update(anyString(), any(Object[].class));

        int result = repository.batchInsertIfAbsent(List.of(entity));

        assertEquals(1, result);
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(sqlCaptor.capture(), paramsCaptor.capture());

        String sql = sqlCaptor.getValue();
        assertTrue(sql.startsWith("INSERT INTO security_events"));
        assertTrue(sql.contains("ON CONFLICT (event_id) DO NOTHING"));
        assertEquals(6, paramsCaptor.getValue().length);
    }

    @Test
    void batchInsertShouldFlattenParamsForMultipleEntities() {
        SecurityEventEntity e1 = buildEntity();
        SecurityEventEntity e2 = buildEntity();
        doReturn(2).when(jdbcTemplate).update(anyString(), any(Object[].class));

        int result = repository.batchInsertIfAbsent(List.of(e1, e2));

        assertEquals(2, result);
        ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(anyString(), paramsCaptor.capture());
        assertEquals(12, paramsCaptor.getValue().length);
    }

    @Test
    void batchInsertShouldChunkLargeBatches() {
        // Build 120 entities — should produce 3 chunks of 50, 50, 20
        List<SecurityEventEntity> entities = java.util.stream.IntStream.range(0, 120)
                .mapToObj(i -> buildEntity())
                .toList();
        doReturn(50).when(jdbcTemplate).update(anyString(), any(Object[].class));

        int result = repository.batchInsertIfAbsent(entities);

        // 3 chunks × 50 returned per call = 150 (mock returns 50 each time)
        assertEquals(150, result);
        verify(jdbcTemplate, times(3)).update(anyString(), any(Object[].class));
    }

    @Test
    void batchInsertShouldIncludeAllFieldsInCorrectOrder() {
        SecurityEventEntity entity = buildEntity();
        doReturn(1).when(jdbcTemplate).update(anyString(), any(Object[].class));

        repository.batchInsertIfAbsent(List.of(entity));

        ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(anyString(), paramsCaptor.capture());
        Object[] params = paramsCaptor.getValue();
        assertEquals(entity.getEventId().toString(), params[0]);
        assertEquals("ep-001", params[2]);
        assertEquals("process_start", params[3]);
        assertEquals("user-001", params[4]);
        assertEquals("chrome.exe", params[5]);
    }

    private SecurityEventEntity buildEntity() {
        SecurityEventEntity entity = new SecurityEventEntity();
        entity.setEventId(UUID.randomUUID());
        entity.setTimestamp(Instant.now());
        entity.setEndpointId("ep-001");
        entity.setEventType("process_start");
        entity.setUserId("user-001");
        entity.setProcessName("chrome.exe");
        return entity;
    }
}
