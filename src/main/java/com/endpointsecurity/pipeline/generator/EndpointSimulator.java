package com.endpointsecurity.pipeline.generator;

import com.endpointsecurity.pipeline.domain.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.Random;
import java.util.UUID;

public class EndpointSimulator {

    private static final Logger log = LoggerFactory.getLogger(EndpointSimulator.class);

    private final String endpointId;
    private final ProcessNameProvider processNameProvider;
    private final AlertScoreCalculator alertScoreCalculator;
    private final AttackChainGenerator attackChainGenerator;
    private final Random random = new Random();

    private int eventCount = 0;
    private AttackChain activeChain = null;
    private int eventsUntilNextChain;

    public EndpointSimulator(String endpointId,
                             ProcessNameProvider processNameProvider,
                             AlertScoreCalculator alertScoreCalculator,
                             AttackChainGenerator attackChainGenerator) {
        this.endpointId = endpointId;
        this.processNameProvider = processNameProvider;
        this.alertScoreCalculator = alertScoreCalculator;
        this.attackChainGenerator = attackChainGenerator;
        this.eventsUntilNextChain = 50 + random.nextInt(50); // 50-100 events before first chain
    }

    public SecurityEvent generateEvent() {
        eventCount++;

        // Check if we should start an attack chain
        if (activeChain == null && eventCount >= eventsUntilNextChain) {
            activeChain = attackChainGenerator.generateChain();
            log.debug("Endpoint {} starting attack chain: {}", endpointId, activeChain.name());
        }

        // If attack chain is active, generate attack event
        if (activeChain != null && !activeChain.isComplete()) {
            SecurityEvent event = generateAttackEvent();
            activeChain = activeChain.advance();
            if (activeChain.isComplete()) {
                log.debug("Endpoint {} completed attack chain: {}", endpointId, activeChain.name());
                activeChain = null;
                eventsUntilNextChain = eventCount + 50 + random.nextInt(50);
            }
            return event;
        }

        // Normal event generation
        return generateNormalEvent();
    }

    private SecurityEvent generateNormalEvent() {
        String processName = processNameProvider.getRandomProcess();
        EventType eventType = randomEventType();
        String userId = "user-" + String.format("%03d", random.nextInt(50) + 1);

        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId(endpointId)
                .eventType(eventType)
                .userId(userId)
                .processName(processName)
                .isAlert(false)
                .build();
    }

    private SecurityEvent generateAttackEvent() {
        MitreAttackTechnique technique = activeChain.currentStage();
        String processName = technique.getAssociatedProcesses()
                .get(random.nextInt(technique.getAssociatedProcesses().size()));
        EventType eventType = mapTechniqueToEventType(technique);
        String userId = "user-" + String.format("%03d", random.nextInt(10) + 1);

        // Calculate score
        double anomalyZScore = 1.5 + random.nextDouble() * 2.0; // Attack events have higher z-scores
        AlertScoreCalculator.ScoreResult scoreResult =
                alertScoreCalculator.calculate(processName, Instant.now(), technique, anomalyZScore);

        return SecurityEvent.builder()
                .eventId(UUID.randomUUID())
                .timestamp(Instant.now())
                .endpointId(endpointId)
                .eventType(eventType)
                .userId(userId)
                .processName(processName)
                .isAlert(true)
                .alertScore(scoreResult.totalScore())
                .alertReason(technique.formatAlertReason())
                .mitreTechniqueId(technique.getTechniqueId())
                .mitreTactic(technique.getTactic())
                .attackChainId(activeChain.chainId())
                .scoreBreakdown(scoreResult.breakdown())
                .build();
    }

    private EventType randomEventType() {
        EventType[] types = EventType.values();
        return types[random.nextInt(types.length)];
    }

    private EventType mapTechniqueToEventType(MitreAttackTechnique technique) {
        return switch (technique.getTactic()) {
            case "Execution", "Discovery", "Credential Access", "Persistence" -> EventType.PROCESS_START;
            case "Exfiltration", "Command and Control", "Lateral Movement" -> EventType.NETWORK_CONNECTION;
            case "Defense Evasion" -> EventType.FILE_ACCESS;
            default -> EventType.PROCESS_START;
        };
    }

    public String getEndpointId() { return endpointId; }
}
