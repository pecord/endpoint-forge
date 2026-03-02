package com.endpointsecurity.pipeline.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.ingestion")
public class IngestionProperties {

    private int maxBatchSize = 500;
    private int pgWriterPoolSize = 2;
    private int mongoWriterPoolSize = 2;

    public int getMaxBatchSize() {
        return maxBatchSize;
    }

    public void setMaxBatchSize(int maxBatchSize) {
        this.maxBatchSize = maxBatchSize;
    }

    public int getPgWriterPoolSize() {
        return pgWriterPoolSize;
    }

    public void setPgWriterPoolSize(int pgWriterPoolSize) {
        this.pgWriterPoolSize = pgWriterPoolSize;
    }

    public int getMongoWriterPoolSize() {
        return mongoWriterPoolSize;
    }

    public void setMongoWriterPoolSize(int mongoWriterPoolSize) {
        this.mongoWriterPoolSize = mongoWriterPoolSize;
    }
}
