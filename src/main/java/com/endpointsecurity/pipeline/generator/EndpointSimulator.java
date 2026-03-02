package com.endpointsecurity.pipeline.generator;

import com.endpointsecurity.pipeline.domain.model.*;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Random;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class EndpointSimulator {

    private static final Logger log = LoggerFactory.getLogger(EndpointSimulator.class);

    private static final int CHAIN_SIZE = 4; // alerts per attack chain

    private final String endpointId;
    private final ProcessNameProvider processNameProvider;
    private final AlertScoreCalculator alertScoreCalculator;
    private final AttackChainGenerator attackChainGenerator;
    private final int alertPercentage;
    private final Random random = new SecureRandom();

    private int eventCount = 0;
    private AttackChain activeChain = null;
    private int eventsUntilNextChain;

    public EndpointSimulator(
            String endpointId,
            ProcessNameProvider processNameProvider,
            AlertScoreCalculator alertScoreCalculator,
            AttackChainGenerator attackChainGenerator) {
        this(endpointId, processNameProvider, alertScoreCalculator, attackChainGenerator, 3);
    }

    public EndpointSimulator(
            String endpointId,
            ProcessNameProvider processNameProvider,
            AlertScoreCalculator alertScoreCalculator,
            AttackChainGenerator attackChainGenerator,
            int alertPercentage) {
        this.endpointId = endpointId;
        this.processNameProvider = processNameProvider;
        this.alertScoreCalculator = alertScoreCalculator;
        this.attackChainGenerator = attackChainGenerator;
        this.alertPercentage = Math.clamp(alertPercentage, 1, 50);
        this.eventsUntilNextChain = calculateChainInterval();
    }

    /**
     * Calculates the number of normal events between attack chains to achieve
     * the target alert percentage. Each chain produces CHAIN_SIZE alerts, so
     * the interval is CHAIN_SIZE / (alertPercentage / 100), with ±20% jitter.
     */
    private int calculateChainInterval() {
        int targetInterval = (int) (CHAIN_SIZE * 100.0 / alertPercentage);
        int jitter = Math.max(1, targetInterval / 5);
        return targetInterval - jitter + random.nextInt(2 * jitter + 1);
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
                eventsUntilNextChain = eventCount + calculateChainInterval();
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
        String processName = technique
                .getAssociatedProcesses()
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

    public String getEndpointId() {
        return endpointId;
    }
}
