package com.endpointsecurity.pipeline.ingestion;

import com.endpointsecurity.pipeline.config.IngestionProperties;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.pipeline.output.EventFileReader;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
@Profile({"ingest", "default"})
public class FileIngestionRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(FileIngestionRunner.class);

    private final EventFileReader fileReader;
    private final EventRouter eventRouter;
    private final DeadLetterFileWriter deadLetterWriter;
    private final String outputFile;
    private final Counter fileEventsIngestedCounter;
    private final int chunkSize;

    public FileIngestionRunner(
            EventFileReader fileReader,
            EventRouter eventRouter,
            DeadLetterFileWriter deadLetterWriter,
            @Value("${app.pipeline.output-file:data/events.jsonl}") String outputFile,
            MeterRegistry meterRegistry,
            IngestionProperties ingestionProperties) {
        this.fileReader = fileReader;
        this.eventRouter = eventRouter;
        this.deadLetterWriter = deadLetterWriter;
        this.outputFile = outputFile;
        this.fileEventsIngestedCounter = meterRegistry.counter("file.events.ingested");
        this.chunkSize = ingestionProperties.getMaxBatchSize();
    }

    @Override
    public void run(String... args) throws IOException {
        Path path = Path.of(outputFile);
        if (!Files.exists(path) || Files.size(path) == 0) {
            log.info("No existing data file found at {}. Skipping batch ingestion.", path);
            return;
        }

        if (log.isInfoEnabled()) {
            log.info("Starting batch ingestion from {} (format: {})", path, fileReader.formatName());
        }
        int[] result = readAndRouteChunks(path);

        if (result[0] > 0) {
            fileEventsIngestedCounter.increment(result[0]);
        }

        log.info(
                "Batch ingestion complete: {} events ingested, {} parse errors, {} route errors",
                result[0],
                result[1],
                result[2]);

        if (result[2] > 0) {
            log.warn("Skipping file clear due to {} route errors — file will be replayed on next restart", result[2]);
        } else {
            Files.write(path, new byte[0]);
            log.info("Cleared data file after batch ingestion");
        }
    }

    private int[] readAndRouteChunks(Path path) throws IOException {
        int totalIngested = 0;
        int parseErrors = 0;
        int routeErrors = 0;
        List<SecurityEvent> chunk = new ArrayList<>(chunkSize);

        try (BufferedReader reader = Files.newBufferedReader(path)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                SecurityEvent event = parseLine(line);
                if (event == null) {
                    parseErrors++;
                    if (parseErrors <= 5) {
                        log.warn("Failed to parse line #{}", parseErrors);
                    }
                    continue;
                }
                chunk.add(event);
                if (chunk.size() >= chunkSize) {
                    int flushed = flushChunk(chunk);
                    totalIngested += Math.max(flushed, 0);
                    routeErrors += Math.max(-flushed, 0);
                }
            }
        }

        if (!chunk.isEmpty()) {
            int flushed = flushChunk(chunk);
            totalIngested += Math.max(flushed, 0);
            routeErrors += Math.max(-flushed, 0);
        }

        return new int[] {totalIngested, parseErrors, routeErrors};
    }

    private SecurityEvent parseLine(String line) {
        try {
            return fileReader.parseLine(line);
        } catch (Exception e) {
            return null;
        }
    }

    /** Returns positive count on success, negative count (negated chunk size) on failure. */
    private int flushChunk(List<SecurityEvent> chunk) {
        List<SecurityEvent> batch = List.copyOf(chunk);
        chunk.clear();
        try {
            eventRouter.routeBatch(batch);
            return batch.size();
        } catch (Exception e) {
            log.error("Failed to route batch of {} events, dead-lettering: {}", batch.size(), e.getMessage());
            deadLetterWriter.write(batch);
            return -batch.size();
        }
    }
}
