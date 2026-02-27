package com.endpointsecurity.pipeline.ingestion;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicLong;

@Service
public class DataIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DataIngestionService.class);

    private final EventRouter eventRouter;
    private final AtomicLong pgCount = new AtomicLong(0);
    private final AtomicLong mongoCount = new AtomicLong(0);

    public DataIngestionService(EventRouter eventRouter) {
        this.eventRouter = eventRouter;
    }

    public void ingest(SecurityEvent event) {
        eventRouter.route(event);
        if (event.isAlert()) {
            long count = mongoCount.incrementAndGet();
            if (count % 10 == 0) {
                log.debug("MongoDB alert count: {}", count);
            }
        } else {
            long count = pgCount.incrementAndGet();
            if (count % 100 == 0) {
                log.debug("PostgreSQL event count: {}", count);
            }
        }
    }

    public long getPostgresCount() { return pgCount.get(); }
    public long getMongoCount() { return mongoCount.get(); }
}
