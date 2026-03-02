package com.endpointsecurity.pipeline.persistence.postgres.repository;

import com.endpointsecurity.pipeline.persistence.postgres.entity.SecurityEventEntity;
import java.sql.Timestamp;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

class SecurityEventRepositoryCustomImpl implements SecurityEventRepositoryCustom {

    private static final String INSERT_PREFIX = "INSERT INTO security_events "
            + "(event_id, timestamp, endpoint_id, event_type, user_id, process_name, created_at) VALUES ";
    private static final String ROW_PLACEHOLDER = "(CAST(? AS uuid), ?, ?, ?, ?, ?, NOW())";
    private static final String CONFLICT_SUFFIX = " ON CONFLICT (event_id) DO NOTHING";
    private static final int CHUNK_SIZE = 50;

    private final JdbcTemplate jdbcTemplate;

    SecurityEventRepositoryCustomImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public int batchInsertIfAbsent(List<SecurityEventEntity> entities) {
        if (entities.isEmpty()) {
            return 0;
        }

        int total = 0;
        for (int start = 0; start < entities.size(); start += CHUNK_SIZE) {
            int end = Math.min(start + CHUNK_SIZE, entities.size());
            List<SecurityEventEntity> chunk = entities.subList(start, end);
            String sql = buildMultiRowSql(chunk.size());
            Object[] params = flattenParams(chunk);
            total += jdbcTemplate.update(sql, params);
        }
        return total;
    }

    private String buildMultiRowSql(int rowCount) {
        StringBuilder sb = new StringBuilder(
                INSERT_PREFIX.length() + rowCount * (ROW_PLACEHOLDER.length() + 1) + CONFLICT_SUFFIX.length());
        sb.append(INSERT_PREFIX);
        for (int i = 0; i < rowCount; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(ROW_PLACEHOLDER);
        }
        sb.append(CONFLICT_SUFFIX);
        return sb.toString();
    }

    private Object[] flattenParams(List<SecurityEventEntity> entities) {
        int paramsPerRow = 6;
        Object[] params = new Object[entities.size() * paramsPerRow];
        int idx = 0;
        for (SecurityEventEntity e : entities) {
            params[idx++] = e.getEventId().toString();
            params[idx++] = Timestamp.from(e.getTimestamp());
            params[idx++] = e.getEndpointId();
            params[idx++] = e.getEventType();
            params[idx++] = e.getUserId();
            params[idx++] = e.getProcessName();
        }
        return params;
    }
}
