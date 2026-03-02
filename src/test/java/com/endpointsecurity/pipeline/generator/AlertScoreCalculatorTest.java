package com.endpointsecurity.pipeline.generator;

import static org.junit.jupiter.api.Assertions.*;

import com.endpointsecurity.pipeline.domain.model.MitreAttackTechnique;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

class AlertScoreCalculatorTest {

    private final ProcessNameProvider processNameProvider = new ProcessNameProvider();
    private final AlertScoreCalculator calculator = new AlertScoreCalculator(processNameProvider);

    @Test
    void shouldCalculateScoreWithinValidRange() {
        AlertScoreCalculator.ScoreResult result =
                calculator.calculate("chrome.exe", Instant.now(), MitreAttackTechnique.T1082, 1.0);

        assertTrue(
                result.totalScore() >= 1 && result.totalScore() <= 100,
                "Score should be between 1 and 100, was: " + result.totalScore());
    }

    @Test
    void shouldIncludeAllBreakdownFactors() {
        AlertScoreCalculator.ScoreResult result =
                calculator.calculate("mimikatz.exe", Instant.now(), MitreAttackTechnique.T1003_001, 2.5);

        assertNotNull(result.breakdown());
        assertTrue(result.breakdown().containsKey("processRarity"));
        assertTrue(result.breakdown().containsKey("timeOfDay"));
        assertTrue(result.breakdown().containsKey("tacticSeverity"));
        assertTrue(result.breakdown().containsKey("anomalyScore"));
        assertTrue(result.breakdown().containsKey("parentProcess"));
    }

    @Test
    void shouldScoreHigherForSuspiciousProcess() {
        AlertScoreCalculator.ScoreResult normalResult =
                calculator.calculate("chrome.exe", Instant.now(), MitreAttackTechnique.T1082, 1.0);
        AlertScoreCalculator.ScoreResult suspiciousResult =
                calculator.calculate("mimikatz.exe", Instant.now(), MitreAttackTechnique.T1003_001, 1.0);

        assertTrue(suspiciousResult.totalScore() > normalResult.totalScore(), "Suspicious process should score higher");
    }

    @Test
    void shouldScoreHigherOutsideBusinessHours() {
        // 2AM UTC — outside business hours
        Instant lateNight =
                ZonedDateTime.of(2025, 1, 15, 2, 0, 0, 0, ZoneOffset.UTC).toInstant();
        // 10AM UTC — business hours
        Instant businessHours =
                ZonedDateTime.of(2025, 1, 15, 10, 0, 0, 0, ZoneOffset.UTC).toInstant();

        AlertScoreCalculator.ScoreResult nightResult =
                calculator.calculate("cmd.exe", lateNight, MitreAttackTechnique.T1059_003, 1.0);
        AlertScoreCalculator.ScoreResult dayResult =
                calculator.calculate("cmd.exe", businessHours, MitreAttackTechnique.T1059_003, 1.0);

        assertTrue(
                nightResult.breakdown().get("timeOfDay") > dayResult.breakdown().get("timeOfDay"),
                "Nighttime events should have higher time-of-day score");
    }
}
