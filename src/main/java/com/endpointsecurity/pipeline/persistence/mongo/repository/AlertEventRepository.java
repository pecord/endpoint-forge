package com.endpointsecurity.pipeline.persistence.mongo.repository;

import com.endpointsecurity.pipeline.persistence.mongo.document.AlertEventDocument;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AlertEventRepository extends MongoRepository<AlertEventDocument, String> {

    List<AlertEventDocument> findByEndpointIdAndAlertScoreGreaterThanEqual(
            String endpointId, int minScore, Pageable pageable);

    List<AlertEventDocument> findByEndpointId(String endpointId, Pageable pageable);

    List<AlertEventDocument> findByAlertScoreGreaterThanEqual(int minScore, Pageable pageable);

    List<AlertEventDocument> findByOrderByTimestampDesc(Pageable pageable);

    long countByEndpointId(String endpointId);

    List<AlertEventDocument> findByEndpointIdOrderByAlertScoreDesc(String endpointId, Pageable pageable);

    List<AlertEventDocument> findByAttackChainIdOrderByTimestampAsc(String attackChainId);
}
