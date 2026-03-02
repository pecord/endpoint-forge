package com.endpointsecurity.pipeline.generator;

import static org.junit.jupiter.api.Assertions.*;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EventGeneratorTest {

    private ProcessNameProvider processNameProvider;
    private AlertScoreCalculator alertScoreCalculator;
    private AttackChainGenerator attackChainGenerator;

    @BeforeEach
    void setUp() {
        processNameProvider = new ProcessNameProvider();
        alertScoreCalculator = new AlertScoreCalculator(processNameProvider);
        attackChainGenerator = new AttackChainGenerator();
    }

    @Test
    void endpointSimulatorShouldGenerateEvents() {
        EndpointSimulator simulator =
                new EndpointSimulator("test-endpoint", processNameProvider, alertScoreCalculator, attackChainGenerator);

        SecurityEvent event = simulator.generateEvent();

        assertNotNull(event);
        assertNotNull(event.getEventId());
        assertNotNull(event.getTimestamp());
        assertEquals("test-endpoint", event.getEndpointId());
        assertNotNull(event.getEventType());
        assertNotNull(event.getUserId());
        assertNotNull(event.getProcessName());
    }

    @Test
    void shouldGenerateMixOfNormalAndAlertEvents() {
        EndpointSimulator simulator =
                new EndpointSimulator("test-endpoint", processNameProvider, alertScoreCalculator, attackChainGenerator);

        List<SecurityEvent> events = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            events.add(simulator.generateEvent());
        }

        long alertCount = events.stream().filter(SecurityEvent::isAlert).count();
        long normalCount = events.size() - alertCount;

        assertTrue(normalCount > 0, "Should have normal events");
        // After ~50-100 events, an attack chain of 4 alerts should trigger
        assertTrue(alertCount > 0, "Should have alert events after enough generation cycles");
    }

    @Test
    void alertEventsShouldHaveRequiredFields() {
        EndpointSimulator simulator =
                new EndpointSimulator("test-endpoint", processNameProvider, alertScoreCalculator, attackChainGenerator);

        // Generate enough events to trigger an attack chain
        List<SecurityEvent> alerts = new ArrayList<>();
        for (int i = 0; i < 200 && alerts.size() < 4; i++) {
            SecurityEvent event = simulator.generateEvent();
            if (event.isAlert()) {
                alerts.add(event);
            }
        }

        assertFalse(alerts.isEmpty(), "Should have generated at least one alert");

        for (SecurityEvent alert : alerts) {
            assertTrue(alert.isAlert());
            assertNotNull(alert.getAlertScore(), "Alert should have a score");
            assertTrue(
                    alert.getAlertScore() >= 1 && alert.getAlertScore() <= 100,
                    "Score should be 1-100, was: " + alert.getAlertScore());
            assertNotNull(alert.getAlertReason(), "Alert should have a reason");
            assertNotNull(alert.getMitreTechniqueId(), "Alert should have MITRE technique ID");
            assertNotNull(alert.getMitreTactic(), "Alert should have MITRE tactic");
            assertNotNull(alert.getAttackChainId(), "Alert should have attack chain ID");
            assertNotNull(alert.getScoreBreakdown(), "Alert should have score breakdown");
        }
    }

    @Test
    void attackChainAlertsShouldShareChainId() {
        EndpointSimulator simulator =
                new EndpointSimulator("test-endpoint", processNameProvider, alertScoreCalculator, attackChainGenerator);

        List<SecurityEvent> alerts = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            SecurityEvent event = simulator.generateEvent();
            if (event.isAlert()) {
                alerts.add(event);
            }
        }

        // Group by chain ID — at least one chain should have multiple alerts
        var chainGroups = alerts.stream().collect(Collectors.groupingBy(SecurityEvent::getAttackChainId));

        boolean hasMultiAlertChain = chainGroups.values().stream().anyMatch(group -> group.size() > 1);

        assertTrue(hasMultiAlertChain, "At least one attack chain should have multiple correlated alerts");
    }

    @Test
    void normalEventsShouldNotBeDenylisted() {
        EndpointSimulator simulator =
                new EndpointSimulator("test-endpoint", processNameProvider, alertScoreCalculator, attackChainGenerator);

        Set<String> denylist = Set.of("system_idle_process", "svchost.exe");

        for (int i = 0; i < 100; i++) {
            SecurityEvent event = simulator.generateEvent();
            if (!event.isAlert()) {
                // Normal events come from ProcessNameProvider which shouldn't include denylisted
                // (denylist filtering happens in the pipeline, not the generator, so this verifies
                // the generator doesn't produce them either since they're not in the weighted list)
                assertFalse(
                        denylist.contains(event.getProcessName().toLowerCase(java.util.Locale.ROOT)),
                        "Generator should not produce denylisted process: " + event.getProcessName());
            }
        }
    }

    @Test
    void shouldGenerateMultipleEventTypes() {
        EndpointSimulator simulator =
                new EndpointSimulator("test-endpoint", processNameProvider, alertScoreCalculator, attackChainGenerator);

        Set<String> eventTypes = new java.util.HashSet<>();
        for (int i = 0; i < 100; i++) {
            eventTypes.add(simulator.generateEvent().getEventType().getValue());
        }

        assertTrue(eventTypes.size() >= 2, "Should produce multiple event types, got: " + eventTypes);
    }
}
