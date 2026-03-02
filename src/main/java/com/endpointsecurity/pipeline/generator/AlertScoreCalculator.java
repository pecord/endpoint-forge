package com.endpointsecurity.pipeline.generator;

import com.endpointsecurity.pipeline.domain.model.MitreAttackTechnique;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"ingest", "default"})
public class AlertScoreCalculator {

    private static final Set<String> SUSPICIOUS_PARENTS =
            Set.of("cmd.exe", "powershell.exe", "wscript.exe", "cscript.exe");

    private final ProcessNameProvider processNameProvider;

    public AlertScoreCalculator(ProcessNameProvider processNameProvider) {
        this.processNameProvider = processNameProvider;
    }

    public record ScoreResult(int totalScore, Map<String, Integer> breakdown) {}

    public ScoreResult calculate(
            String processName, Instant timestamp, MitreAttackTechnique technique, double anomalyZScore) {
        Map<String, Integer> breakdown = new LinkedHashMap<>();

        // Factor 1: Process rarity (weight: 30)
        int rarityRaw = processNameProvider.getRarityScore(processName);
        int rarityWeighted = (int) Math.round(rarityRaw * 0.30 / 30.0 * 30);
        breakdown.put("processRarity", rarityWeighted);

        // Factor 2: Time of day (weight: 15) — outside 6AM-6PM is suspicious
        int hour = timestamp.atZone(ZoneOffset.UTC).getHour();
        int timeScore = (hour < 6 || hour >= 18) ? 15 : 3;
        breakdown.put("timeOfDay", timeScore);

        // Factor 3: MITRE tactic severity (weight: 25)
        int tacticScore = technique != null ? MitreAttackTechnique.tacticSeverityWeight(technique.getTactic()) : 10;
        breakdown.put("tacticSeverity", tacticScore);

        // Factor 4: Anomaly z-score (weight: 20)
        int anomalyScore = Math.min(20, (int) Math.round(Math.abs(anomalyZScore) * 5));
        breakdown.put("anomalyScore", anomalyScore);

        // Factor 5: Known bad parent process (weight: 10)
        int parentScore = SUSPICIOUS_PARENTS.contains(processName.toLowerCase(Locale.ROOT)) ? 10 : 2;
        breakdown.put("parentProcess", parentScore);

        int total = Math.clamp((long) rarityWeighted + timeScore + tacticScore + anomalyScore + parentScore, 1, 100);

        return new ScoreResult(total, breakdown);
    }
}
