package com.endpointsecurity.pipeline.ingestion;

import com.endpointsecurity.pipeline.config.IngestionProperties;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.persistence.mongo.document.AlertEventDocument;
import com.endpointsecurity.pipeline.persistence.mongo.repository.AlertEventRepository;
import com.endpointsecurity.pipeline.persistence.postgres.entity.SecurityEventEntity;
import com.endpointsecurity.pipeline.persistence.postgres.repository.SecurityEventRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

@Component
public class EventRouter {

    private static final Logger log = LoggerFactory.getLogger(EventRouter.class);
    private static final String TAG_TARGET = "target";
    private static final String TARGET_POSTGRES = "postgres";
    private static final String TARGET_MONGODB = "mongodb";
    private static final int MAX_MONGO_RETRIES = 3;
    private static final long BASE_RETRY_DELAY_MS = 100;

    private final SecurityEventRepository pgRepository;
    private final AlertEventRepository alertRepository;
    private final EventMapper eventMapper;
    private final DeadLetterFileWriter deadLetterWriter;

    private final Timer pgWriteTimer;
    private final Timer mongoWriteTimer;
    private final Timer e2eLatencyTimer;
    private final Counter pgWriteCounter;
    private final Counter mongoWriteCounter;
    private final Counter pgErrorCounter;
    private final Counter mongoErrorCounter;

    private final ExecutorService pgPool;
    private final ExecutorService mongoPool;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public EventRouter(
            SecurityEventRepository pgRepository,
            AlertEventRepository alertRepository,
            EventMapper eventMapper,
            MeterRegistry meterRegistry,
            DeadLetterFileWriter deadLetterWriter,
            IngestionProperties ingestionProperties,
            ApplicationEventPublisher eventPublisher) {
        this.pgRepository = pgRepository;
        this.alertRepository = alertRepository;
        this.eventMapper = eventMapper;
        this.deadLetterWriter = deadLetterWriter;
        this.eventPublisher = eventPublisher;
        this.pgWriteTimer = meterRegistry.timer("ingestion.db.write.duration", TAG_TARGET, TARGET_POSTGRES);
        this.mongoWriteTimer = meterRegistry.timer("ingestion.db.write.duration", TAG_TARGET, TARGET_MONGODB);
        this.e2eLatencyTimer = meterRegistry.timer("pipeline.e2e.latency");
        this.pgWriteCounter = meterRegistry.counter("ingestion.db.writes", TAG_TARGET, TARGET_POSTGRES);
        this.mongoWriteCounter = meterRegistry.counter("ingestion.db.writes", TAG_TARGET, TARGET_MONGODB);
        this.pgErrorCounter = meterRegistry.counter("ingestion.db.errors", TAG_TARGET, TARGET_POSTGRES);
        this.mongoErrorCounter = meterRegistry.counter("ingestion.db.errors", TAG_TARGET, TARGET_MONGODB);

        if (ingestionProperties != null && ingestionProperties.getPgWriterPoolSize() > 0) {
            this.pgPool = Executors.newFixedThreadPool(
                    ingestionProperties.getPgWriterPoolSize(), namedThreadFactory("pg-writer"));
        } else {
            this.pgPool = null;
        }
        if (ingestionProperties != null && ingestionProperties.getMongoWriterPoolSize() > 0) {
            this.mongoPool = Executors.newFixedThreadPool(
                    ingestionProperties.getMongoWriterPoolSize(), namedThreadFactory("mongo-writer"));
        } else {
            this.mongoPool = null;
        }
    }

    /** Package-private constructor for tests — no writer pools, no event publishing. */
    EventRouter(
            SecurityEventRepository pgRepository,
            AlertEventRepository alertRepository,
            EventMapper eventMapper,
            MeterRegistry meterRegistry,
            DeadLetterFileWriter deadLetterWriter) {
        this(pgRepository, alertRepository, eventMapper, meterRegistry, deadLetterWriter, null, null);
    }

    public void route(SecurityEvent event) {
        routeBatch(List.of(event));
    }

    public void routeBatch(List<SecurityEvent> events) {
        if (events.isEmpty()) {
            return;
        }
        events.forEach(this::recordE2eLatency);

        List<SecurityEventEntity> pgEntities = new ArrayList<>(events.size());
        List<SecurityEvent> alerts = new ArrayList<>();

        for (SecurityEvent event : events) {
            if (event.isAlert()) {
                alerts.add(event);
            } else {
                pgEntities.add(eventMapper.toEntity(event));
            }
        }

        dispatchWrites(pgEntities, alerts);
        publishIngestionEvent(events);
    }

    private void dispatchWrites(List<SecurityEventEntity> pgEntities, List<SecurityEvent> alerts) {
        if (pgPool != null && mongoPool != null) {
            dispatchAsync(pgEntities, alerts);
        } else {
            savePgBatch(pgEntities);
            if (!alerts.isEmpty()) {
                saveAlertsMongo(alerts);
            }
        }
    }

    private void dispatchAsync(List<SecurityEventEntity> pgEntities, List<SecurityEvent> alerts) {
        List<CompletableFuture<Void>> futures = new ArrayList<>(2);
        if (!pgEntities.isEmpty()) {
            futures.add(CompletableFuture.runAsync(() -> savePgBatch(pgEntities), pgPool));
        }
        if (!alerts.isEmpty()) {
            futures.add(CompletableFuture.runAsync(() -> saveAlertsMongo(alerts), mongoPool));
        }
        if (!futures.isEmpty()) {
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
        }
    }

    private void publishIngestionEvent(List<SecurityEvent> events) {
        if (eventPublisher != null) {
            Set<String> endpointIds =
                    events.stream().map(SecurityEvent::getEndpointId).collect(Collectors.toSet());
            eventPublisher.publishEvent(new IngestionBatchEvent(endpointIds));
        }
    }

    @PreDestroy
    void shutdownPools() {
        shutdownPool(pgPool, "pg-writer");
        shutdownPool(mongoPool, "mongo-writer");
    }

    private void savePgBatch(List<SecurityEventEntity> entities) {
        if (entities.isEmpty()) {
            return;
        }
        try {
            pgWriteTimer.record(() -> {
                int inserted = pgRepository.batchInsertIfAbsent(entities);
                pgWriteCounter.increment(inserted);
            });
        } catch (Exception e) {
            pgErrorCounter.increment();
            throw e;
        }
    }

    private void saveAlertsMongo(List<SecurityEvent> alerts) {
        List<AlertEventDocument> documents = new ArrayList<>(alerts.size());
        for (SecurityEvent alert : alerts) {
            documents.add(eventMapper.toDocument(alert));
        }

        for (int attempt = 1; attempt <= MAX_MONGO_RETRIES; attempt++) {
            try {
                mongoWriteTimer.record(() -> {
                    alertRepository.insert(documents);
                    mongoWriteCounter.increment(documents.size());
                });
                return;
            } catch (DuplicateKeyException _) {
                log.debug("Duplicate key on Mongo insert (idempotent), treating as success");
                mongoWriteCounter.increment(documents.size());
                return;
            } catch (Exception e) {
                if (attempt < MAX_MONGO_RETRIES) {
                    long delay = BASE_RETRY_DELAY_MS * (1L << (attempt - 1));
                    log.warn(
                            "Mongo write attempt {}/{} failed, retrying in {}ms: {}",
                            attempt,
                            MAX_MONGO_RETRIES,
                            delay,
                            e.getMessage());
                    try {
                        Thread.sleep(delay);
                    } catch (InterruptedException _) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                } else {
                    mongoErrorCounter.increment();
                    log.error(
                            "Mongo write failed after {} retries, dead-lettering {} alerts: {}",
                            MAX_MONGO_RETRIES,
                            alerts.size(),
                            e.getMessage());
                    deadLetterWriter.write(alerts);
                }
            }
        }
    }

    private void recordE2eLatency(SecurityEvent event) {
        if (event.getTimestamp() != null) {
            Duration latency = Duration.between(event.getTimestamp(), Instant.now());
            if (!latency.isNegative()) {
                e2eLatencyTimer.record(latency);
            }
        }
    }

    private static ThreadFactory namedThreadFactory(String prefix) {
        AtomicInteger counter = new AtomicInteger(1);
        return r -> {
            Thread t = new Thread(r, prefix + "-" + counter.getAndIncrement());
            t.setDaemon(true);
            return t;
        };
    }

    private static void shutdownPool(ExecutorService pool, String name) {
        if (pool == null) {
            return;
        }
        pool.shutdown();
        try {
            if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
                pool.shutdownNow();
                log.warn("{} pool did not terminate within 30 seconds", name);
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
