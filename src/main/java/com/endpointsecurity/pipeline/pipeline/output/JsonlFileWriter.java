package com.endpointsecurity.pipeline.pipeline.output;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "app.pipeline.output-format", havingValue = "jsonl", matchIfMissing = true)
@Profile({"ingest", "default"})
public class JsonlFileWriter implements EventFileWriter {

    private static final Logger log = LoggerFactory.getLogger(JsonlFileWriter.class);
    private static final int BYTES_PER_EVENT_ESTIMATE = 200;

    private final JsonMapper objectMapper;
    private final SecurityEventRecordMapper mapper;
    private final Path outputPath;
    private final Counter fileEventsWrittenCounter;
    private final int bufferSize;
    private final long flushIntervalMs;
    private final long maxBufferBytes;

    private final List<SecurityEvent> buffer;
    private ScheduledExecutorService flushScheduler;
    private long estimatedBytes;
    private BufferedWriter writer;

    public JsonlFileWriter(
            JsonMapper objectMapper,
            SecurityEventRecordMapper mapper,
            @Value("${app.pipeline.output-file:data/events.jsonl}") String outputFile,
            MeterRegistry meterRegistry,
            @Value("${app.pipeline.buffer.size:500}") int bufferSize,
            @Value("${app.pipeline.buffer.flush-interval-ms:250}") long flushIntervalMs,
            @Value("${app.pipeline.buffer.max-bytes:4194304}") long maxBufferBytes) {
        this.objectMapper = objectMapper;
        this.mapper = mapper;
        this.outputPath = Path.of(outputFile);
        this.fileEventsWrittenCounter = meterRegistry.counter("file.events.written");
        this.bufferSize = bufferSize;
        this.flushIntervalMs = flushIntervalMs;
        this.maxBufferBytes = maxBufferBytes;
        this.buffer = new ArrayList<>(bufferSize);
        Gauge.builder("ingest.buffer.depth", buffer, List::size)
                .tag("writer", "jsonl")
                .register(meterRegistry);
    }

    @Override
    @PostConstruct
    @SuppressWarnings("FutureReturnValueIgnored") // Lifecycle managed by flushScheduler.shutdown() in @PreDestroy
    public void init() throws IOException {
        Path parent = outputPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        writer = Files.newBufferedWriter(outputPath, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        flushScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "jsonl-flush");
            t.setDaemon(true);
            return t;
        });
        flushScheduler.scheduleAtFixedRate(this::timedFlush, flushIntervalMs, flushIntervalMs, TimeUnit.MILLISECONDS);
        log.info("JSONL writer initialized: {}", outputPath.toAbsolutePath());
    }

    @Override
    public synchronized void write(SecurityEvent event) {
        buffer.add(event);
        estimatedBytes += BYTES_PER_EVENT_ESTIMATE;
        if (buffer.size() >= bufferSize || estimatedBytes >= maxBufferBytes) {
            drainBuffer();
        }
    }

    @Override
    public synchronized void writeBatch(List<SecurityEvent> events) {
        buffer.addAll(events);
        estimatedBytes += (long) events.size() * BYTES_PER_EVENT_ESTIMATE;
        if (buffer.size() >= bufferSize || estimatedBytes >= maxBufferBytes) {
            drainBuffer();
        }
    }

    @Override
    @PreDestroy
    public void shutdown() {
        if (flushScheduler != null) {
            flushScheduler.shutdown();
        }
        synchronized (this) {
            drainBuffer();
            try {
                if (writer != null) {
                    writer.close();
                    log.info("JSONL writer closed gracefully");
                }
            } catch (IOException e) {
                log.warn("Error closing JSONL writer: {}", e.getMessage());
            }
        }
    }

    private void drainBuffer() {
        if (buffer.isEmpty()) {
            return;
        }
        try {
            for (SecurityEvent event : buffer) {
                Map<String, Object> fields = mapper.toRecord(event);
                writer.write(objectMapper.writeValueAsString(fields));
                writer.newLine();
                fileEventsWrittenCounter.increment();
            }
            writer.flush();
        } catch (IOException e) {
            log.error("Failed to drain buffer to JSONL file", e);
        }
        buffer.clear();
        estimatedBytes = 0;
    }

    private void timedFlush() {
        synchronized (this) {
            if (!buffer.isEmpty()) {
                drainBuffer();
            }
        }
    }

    @Override
    public String formatName() {
        return "jsonl";
    }
}
