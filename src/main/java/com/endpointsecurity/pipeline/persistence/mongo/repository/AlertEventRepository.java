package com.endpointsecurity.pipeline.persistence.mongo.repository;

import com.endpointsecurity.pipeline.persistence.mongo.document.AlertEventDocument;
import com.endpointsecurity.pipeline.persistence.mongo.projection.AttackChainSummary;
import com.endpointsecurity.pipeline.persistence.mongo.projection.TopAlertingEndpoint;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.Aggregation;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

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

    List<AlertEventDocument> findByAttackChainIdIsNotNullOrderByTimestampDesc(Pageable pageable);

    List<AlertEventDocument> findByEventIdIn(Collection<String> eventIds);

    @Aggregation(
            pipeline = {
                "{ $match: { attackChainId: { $ne: null } } }",
                "{ $sort: { timestamp: -1 } }",
                "{ $limit: 200 }",
                "{ $sort: { attackChainId: 1, timestamp: 1 } }",
                "{ $group: { "
                        + "_id: '$attackChainId', "
                        + "endpointId: { $first: '$endpointId' }, "
                        + "alertCount: { $sum: 1 }, "
                        + "maxScore: { $max: '$alertScore' }, "
                        + "firstSeen: { $min: '$timestamp' }, "
                        + "lastSeen: { $max: '$timestamp' }, "
                        + "tactics: { $push: '$mitreTactic' } "
                        + "} }",
                "{ $addFields: { attackChainId: '$_id' } }",
                "{ $sort: { lastSeen: -1 } }",
                "{ $limit: 10 }"
            })
    List<AttackChainSummary> findRecentAttackChainSummaries();

    @Aggregation(
            pipeline = {
                "{ $group: { "
                        + "_id: '$endpointId', "
                        + "alertCount: { $sum: 1 }, "
                        + "maxScore: { $max: '$alertScore' } "
                        + "} }",
                "{ $addFields: { endpointId: '$_id' } }",
                "{ $sort: { alertCount: -1 } }",
                "{ $limit: 10 }"
            })
    List<TopAlertingEndpoint> findTopAlertingEndpoints();
}
