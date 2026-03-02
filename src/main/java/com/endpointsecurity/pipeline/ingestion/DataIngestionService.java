package com.endpointsecurity.pipeline.ingestion;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;

@Service
public class DataIngestionService {

    private final Counter pgCounter;
    private final Counter mongoCounter;

    public DataIngestionService(MeterRegistry meterRegistry) {
        this.pgCounter = meterRegistry.counter("ingestion.db.writes", "target", "postgres");
        this.mongoCounter = meterRegistry.counter("ingestion.db.writes", "target", "mongodb");
    }

    public long getPostgresCount() {
        return (long) pgCounter.count();
    }

    public long getMongoCount() {
        return (long) mongoCounter.count();
    }
}
