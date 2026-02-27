package com.endpointsecurity.pipeline.generator;

import com.endpointsecurity.pipeline.config.GeneratorProperties;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.ingestion.DataIngestionService;
import com.endpointsecurity.pipeline.pipeline.EventPipeline;
import com.endpointsecurity.pipeline.pipeline.output.JsonlFileWriter;
import com.endpointsecurity.pipeline.service.EventStreamService;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class EventGenerator {

    private static final Logger log = LoggerFactory.getLogger(EventGenerator.class);

    private final GeneratorProperties properties;
    private final ProcessNameProvider processNameProvider;
    private final AlertScoreCalculator alertScoreCalculator;
    private final AttackChainGenerator attackChainGenerator;
    private final EventPipeline pipeline;
    private final JsonlFileWriter jsonlFileWriter;
    private final DataIngestionService ingestionService;
    private final EventStreamService eventStreamService;

    private final List<EndpointSimulator> simulators = new ArrayList<>();

    public EventGenerator(GeneratorProperties properties,
                          ProcessNameProvider processNameProvider,
                          AlertScoreCalculator alertScoreCalculator,
                          AttackChainGenerator attackChainGenerator,
                          EventPipeline pipeline,
                          JsonlFileWriter jsonlFileWriter,
                          DataIngestionService ingestionService,
                          EventStreamService eventStreamService) {
        this.properties = properties;
        this.processNameProvider = processNameProvider;
        this.alertScoreCalculator = alertScoreCalculator;
        this.attackChainGenerator = attackChainGenerator;
        this.pipeline = pipeline;
        this.jsonlFileWriter = jsonlFileWriter;
        this.ingestionService = ingestionService;
        this.eventStreamService = eventStreamService;
    }

    @PostConstruct
    public void init() {
        for (int i = 0; i < properties.getEndpointCount(); i++) {
            String endpointId = UUID.randomUUID().toString();
            simulators.add(new EndpointSimulator(
                    endpointId, processNameProvider, alertScoreCalculator, attackChainGenerator));
        }
        log.info("Initialized {} endpoint simulators", simulators.size());
    }

    @Scheduled(fixedDelayString = "${app.generator.batch-interval-ms:2000}")
    public void generateBatch() {
        int eventsPerEndpoint = Math.max(1, properties.getEventsPerBatch() / simulators.size());
        int processed = 0;
        int filtered = 0;

        for (EndpointSimulator simulator : simulators) {
            for (int i = 0; i < eventsPerEndpoint; i++) {
                SecurityEvent rawEvent = simulator.generateEvent();
                Optional<SecurityEvent> result = pipeline.process(rawEvent);

                if (result.isPresent()) {
                    SecurityEvent event = result.get();
                    jsonlFileWriter.write(event);
                    ingestionService.ingest(event);
                    eventStreamService.broadcast(event);
                    processed++;
                } else {
                    filtered++;
                }
            }
        }

        log.debug("Generated batch: {} processed, {} filtered", processed, filtered);
    }

    public List<String> getEndpointIds() {
        return simulators.stream().map(EndpointSimulator::getEndpointId).toList();
    }
}
