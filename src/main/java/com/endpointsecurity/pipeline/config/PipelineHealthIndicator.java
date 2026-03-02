package com.endpointsecurity.pipeline.config;

import com.endpointsecurity.pipeline.ingestion.DataIngestionService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;
import org.springframework.stereotype.Component;

@Component
public class PipelineHealthIndicator implements HealthIndicator {

    private final DataIngestionService ingestionService;
    private final MeterRegistry meterRegistry;

    public PipelineHealthIndicator(DataIngestionService ingestionService, MeterRegistry meterRegistry) {
        this.ingestionService = ingestionService;
        this.meterRegistry = meterRegistry;
    }

    @Override
    public Health health() {
        long pgCount = ingestionService.getPostgresCount();
        long mongoCount = ingestionService.getMongoCount();

        Health.Builder builder = Health.up()
                .withDetail("postgresNonAlertEvents", pgCount)
                .withDetail("mongoAlertEvents", mongoCount)
                .withDetail("totalIngested", pgCount + mongoCount);

        double pgErrors = getCounterValueWithTag("ingestion.db.errors", "target", "postgres");
        double mongoErrors = getCounterValueWithTag("ingestion.db.errors", "target", "mongodb");
        double deadLetterCount = getCounterValue("pipeline.dead.letter.written");

        builder.withDetail("deadLetterCount", (long) deadLetterCount);

        if (pgErrors > 0 || mongoErrors > 0) {
            builder.withDetail("pgErrors", (long) pgErrors);
            builder.withDetail("mongoErrors", (long) mongoErrors);
            builder.down();
        } else if (deadLetterCount > 0) {
            builder.status(new Status("DEGRADED"));
        }

        return builder.build();
    }

    private double getCounterValue(String name) {
        Counter counter = meterRegistry.find(name).counter();
        return counter != null ? counter.count() : 0.0;
    }

    private double getCounterValueWithTag(String name, String tagKey, String tagValue) {
        Counter counter = meterRegistry.find(name).tag(tagKey, tagValue).counter();
        return counter != null ? counter.count() : 0.0;
    }
}
