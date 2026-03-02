package com.endpointsecurity.pipeline.persistence.mongo.projection;

public record TopAlertingEndpoint(String endpointId, long alertCount, int maxScore) {}
