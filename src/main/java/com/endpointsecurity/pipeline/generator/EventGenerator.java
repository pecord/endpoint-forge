package com.endpointsecurity.pipeline.generator;

import com.endpointsecurity.pipeline.config.GeneratorProperties;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile({"ingest", "default"})
public class EventGenerator {

    private static final Logger log = LoggerFactory.getLogger(EventGenerator.class);

    private final GeneratorProperties properties;
    private final ProcessNameProvider processNameProvider;
    private final AlertScoreCalculator alertScoreCalculator;
    private final AttackChainGenerator attackChainGenerator;
    private final EventDispatcher dispatcher;

    private final DistributionSummary batchSizeSummary;

    private final List<EndpointSimulator> simulators = new ArrayList<>();

    public EventGenerator(
            GeneratorProperties properties,
            ProcessNameProvider processNameProvider,
            AlertScoreCalculator alertScoreCalculator,
            AttackChainGenerator attackChainGenerator,
            EventDispatcher dispatcher,
            MeterRegistry meterRegistry) {
        this.properties = properties;
        this.processNameProvider = processNameProvider;
        this.alertScoreCalculator = alertScoreCalculator;
        this.attackChainGenerator = attackChainGenerator;
        this.dispatcher = dispatcher;
        this.batchSizeSummary = meterRegistry.summary("pipeline.batch.size");
    }

    @PostConstruct
    public void init() {
        String effectiveId = resolveInstanceId();
        for (int i = 0; i < properties.getEndpointCount(); i++) {
            String endpointId = effectiveId + "-endpoint-" + i;
            simulators.add(new EndpointSimulator(
                    endpointId,
                    processNameProvider,
                    alertScoreCalculator,
                    attackChainGenerator,
                    properties.getAlertPercentage()));
        }
        log.info("Initialized {} endpoint simulators with instance '{}'", simulators.size(), effectiveId);
    }

    private String resolveInstanceId() {
        String configured = properties.getInstanceId();
        if (configured != null && !configured.isBlank()) {
            return configured;
        }
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (java.net.UnknownHostException _) {
            return UUID.randomUUID().toString().substring(0, 8);
        }
    }

    @Scheduled(fixedDelayString = "${app.generator.batch-interval-ms:2000}")
    public void generateBatch() {
        int eventsPerEndpoint = Math.max(1, properties.getEventsPerBatch() / simulators.size());
        List<SecurityEvent> rawEvents = new ArrayList<>();

        for (EndpointSimulator simulator : simulators) {
            for (int i = 0; i < eventsPerEndpoint; i++) {
                rawEvents.add(simulator.generateEvent());
            }
        }

        EventDispatcher.DispatchResult result = dispatcher.dispatch(rawEvents);
        batchSizeSummary.record(result.processed());
        log.debug("Generated batch: {} processed, {} filtered", result.processed(), result.filtered());
    }

    public List<String> getEndpointIds() {
        return simulators.stream().map(EndpointSimulator::getEndpointId).toList();
    }
}
