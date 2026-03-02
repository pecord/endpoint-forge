package com.endpointsecurity.pipeline.ingestion;

import java.util.Set;

public record IngestionBatchEvent(Set<String> endpointIds) {}
