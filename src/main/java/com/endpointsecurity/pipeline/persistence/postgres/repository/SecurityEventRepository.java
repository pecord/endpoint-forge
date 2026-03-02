package com.endpointsecurity.pipeline.persistence.postgres.repository;

import com.endpointsecurity.pipeline.persistence.postgres.entity.SecurityEventEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SecurityEventRepository
        extends JpaRepository<SecurityEventEntity, Long>, SecurityEventRepositoryCustom {

    long countByEndpointId(String endpointId);

    boolean existsByEndpointId(String endpointId);

    @Query("SELECT e.processName, COUNT(e) as cnt FROM SecurityEventEntity e "
            + "WHERE e.endpointId = :endpointId GROUP BY e.processName ORDER BY cnt DESC")
    List<Object[]> findProcessCountsByEndpointId(@Param("endpointId") String endpointId);

    @Query("SELECT e.eventType, COUNT(e) as cnt FROM SecurityEventEntity e "
            + "WHERE e.endpointId = :endpointId GROUP BY e.eventType ORDER BY cnt DESC")
    List<Object[]> findEventTypeCountsByEndpointId(@Param("endpointId") String endpointId);

    @Query("SELECT DISTINCT e.endpointId FROM SecurityEventEntity e")
    List<String> findDistinctEndpointIds();

    @Query("SELECT COUNT(DISTINCT e.endpointId) FROM SecurityEventEntity e")
    long countDistinctEndpoints();

    @Query("SELECT e.eventType, COUNT(e) as cnt FROM SecurityEventEntity e GROUP BY e.eventType ORDER BY cnt DESC")
    List<Object[]> findGlobalEventTypeCounts();

    @Modifying
    @Query(
            nativeQuery = true,
            value = "INSERT INTO security_events "
                    + "(event_id, timestamp, endpoint_id, event_type, user_id, process_name, created_at) "
                    + "VALUES (CAST(:#{#e.eventId} AS uuid), :#{#e.timestamp}, :#{#e.endpointId}, "
                    + ":#{#e.eventType}, :#{#e.userId}, :#{#e.processName}, NOW()) "
                    + "ON CONFLICT (event_id) DO NOTHING")
    int insertIfAbsent(@Param("e") SecurityEventEntity e);
}
