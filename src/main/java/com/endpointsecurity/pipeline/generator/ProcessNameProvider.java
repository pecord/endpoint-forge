package com.endpointsecurity.pipeline.generator;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"ingest", "default"})
public class ProcessNameProvider {

    private static final double WEIGHT_RARE = 0.02;
    private static final double WEIGHT_UNCOMMON = 0.05;
    private static final double WEIGHT_COMMON = 0.10;

    private static final NavigableMap<Double, String> WEIGHTED_PROCESSES = new TreeMap<>();
    private static final Set<String> RARE_PROCESSES =
            Set.of("mimikatz.exe", "psexec.exe", "procdump.exe", "certutil.exe", "bitsadmin.exe");

    private final Random random = new SecureRandom();

    static {
        double cumulative = 0.0;
        // Common processes (high weight = frequently seen)
        cumulative = addProcess(cumulative, 0.25, "chrome.exe");
        cumulative = addProcess(cumulative, 0.15, "explorer.exe");
        cumulative = addProcess(cumulative, 0.12, "outlook.exe");
        cumulative = addProcess(cumulative, 0.10, "code.exe");
        cumulative = addProcess(cumulative, 0.08, "java.exe");
        cumulative = addProcess(cumulative, 0.06, "python.exe");
        // Less common
        cumulative = addProcess(cumulative, 0.05, "cmd.exe");
        cumulative = addProcess(cumulative, 0.04, "powershell.exe");
        cumulative = addProcess(cumulative, 0.03, "notepad.exe");
        cumulative = addProcess(cumulative, 0.02, "mstsc.exe");
        // Rare / suspicious
        cumulative = addProcess(cumulative, 0.02, "curl.exe");
        cumulative = addProcess(cumulative, 0.02, "reg.exe");
        cumulative = addProcess(cumulative, 0.015, "certutil.exe");
        cumulative = addProcess(cumulative, 0.01, "systeminfo.exe");
        cumulative = addProcess(cumulative, 0.01, "whoami.exe");
        cumulative = addProcess(cumulative, 0.005, "psexec.exe");
        cumulative = addProcess(cumulative, 0.005, "mimikatz.exe");
        addProcess(cumulative, 0.005, "procdump.exe");
    }

    private static double addProcess(double base, double weight, String name) {
        double newCumulative = base + weight;
        WEIGHTED_PROCESSES.put(newCumulative, name);
        return newCumulative;
    }

    public String getRandomProcess() {
        double value = random.nextDouble() * WEIGHTED_PROCESSES.lastKey();
        return WEIGHTED_PROCESSES.ceilingEntry(value).getValue();
    }

    public int getRarityScore(String processName) {
        if (RARE_PROCESSES.contains(processName.toLowerCase(Locale.ROOT))) {
            return 30;
        }
        double weight = lookupWeight(processName);
        if (weight < 0) {
            return 20; // Unknown process is suspicious
        }
        return scoreForWeight(weight);
    }

    private double lookupWeight(String processName) {
        for (Map.Entry<Double, String> entry : WEIGHTED_PROCESSES.entrySet()) {
            if (entry.getValue().equalsIgnoreCase(processName)) {
                Double prev = WEIGHTED_PROCESSES.lowerKey(entry.getKey());
                return prev == null ? entry.getKey() : entry.getKey() - prev;
            }
        }
        return -1;
    }

    private static int scoreForWeight(double weight) {
        if (weight < WEIGHT_RARE) {
            return 25;
        }
        if (weight < WEIGHT_UNCOMMON) {
            return 15;
        }
        if (weight < WEIGHT_COMMON) {
            return 8;
        }
        return 3;
    }
}
