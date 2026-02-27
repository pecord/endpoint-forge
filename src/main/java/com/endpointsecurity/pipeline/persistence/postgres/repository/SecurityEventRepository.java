package com.endpointsecurity.pipeline.persistence.postgres.repository;

import com.endpointsecurity.pipeline.persistence.postgres.entity.SecurityEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SecurityEventRepository extends JpaRepository<SecurityEventEntity, Long> {

    long countByEndpointId(String endpointId);

    boolean existsByEndpointId(String endpointId);

    @Query("SELECT e.processName, COUNT(e) as cnt FROM SecurityEventEntity e " +
            "WHERE e.endpointId = :endpointId GROUP BY e.processName ORDER BY cnt DESC")
    List<Object[]> findProcessCountsByEndpointId(@Param("endpointId") String endpointId);

    @Query("SELECT e.eventType, COUNT(e) as cnt FROM SecurityEventEntity e " +
            "WHERE e.endpointId = :endpointId GROUP BY e.eventType ORDER BY cnt DESC")
    List<Object[]> findEventTypeCountsByEndpointId(@Param("endpointId") String endpointId);

    @Query("SELECT DISTINCT e.endpointId FROM SecurityEventEntity e")
    List<String> findDistinctEndpointIds();

    @Query("SELECT COUNT(DISTINCT e.endpointId) FROM SecurityEventEntity e")
    long countDistinctEndpoints();

    @Query("SELECT e.eventType, COUNT(e) as cnt FROM SecurityEventEntity e GROUP BY e.eventType ORDER BY cnt DESC")
    List<Object[]> findGlobalEventTypeCounts();
}
