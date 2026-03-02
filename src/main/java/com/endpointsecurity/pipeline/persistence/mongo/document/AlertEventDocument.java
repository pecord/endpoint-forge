package com.endpointsecurity.pipeline.persistence.mongo.document;

import java.time.Instant;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.IndexDirection;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Getter
@Setter
@Document(collection = "alerts")
@CompoundIndex(name = "endpoint_ts_score_idx", def = "{'endpointId': 1, 'timestamp': -1, 'alertScore': 1}")
@CompoundIndex(name = "endpoint_score_idx", def = "{'endpointId': 1, 'alertScore': -1}")
@CompoundIndex(name = "score_ts_idx", def = "{'alertScore': 1, 'timestamp': -1}")
@CompoundIndex(name = "attack_chain_ts_idx", def = "{'attackChainId': 1, 'timestamp': -1}")
public class AlertEventDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String eventId;

    @Indexed(direction = IndexDirection.DESCENDING)
    private Instant timestamp;

    private String endpointId;
    private String eventType;
    private String userId;
    private String processName;

    @Field("isAlert")
    private boolean alert = true;

    private int alertScore;
    private String alertReason;
    private String mitreTechniqueId;
    private String mitreTactic;
    private String attackChainId;
    private Map<String, Integer> scoreBreakdown;
}
