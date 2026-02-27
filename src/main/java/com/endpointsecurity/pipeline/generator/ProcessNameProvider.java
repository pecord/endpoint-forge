package com.endpointsecurity.pipeline.generator;

import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class ProcessNameProvider {

    private static final NavigableMap<Double, String> WEIGHTED_PROCESSES = new TreeMap<>();
    private static final Set<String> RARE_PROCESSES = Set.of(
            "mimikatz.exe", "psexec.exe", "procdump.exe", "certutil.exe", "bitsadmin.exe"
    );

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

    private static double addProcess(double cumulative, double weight, String name) {
        cumulative += weight;
        WEIGHTED_PROCESSES.put(cumulative, name);
        return cumulative;
    }

    private final Random random = new Random();

    public String getRandomProcess() {
        double value = random.nextDouble() * WEIGHTED_PROCESSES.lastKey();
        return WEIGHTED_PROCESSES.ceilingEntry(value).getValue();
    }

    public int getRarityScore(String processName) {
        if (RARE_PROCESSES.contains(processName.toLowerCase())) {
            return 30;
        }
        // Find weight of process
        for (var entry : WEIGHTED_PROCESSES.entrySet()) {
            if (entry.getValue().equalsIgnoreCase(processName)) {
                // Lower weight = rarer = higher score
                double weight = entry.getKey();
                // Previous key gives us the start
                Double prev = WEIGHTED_PROCESSES.lowerKey(entry.getKey());
                double actualWeight = prev == null ? weight : weight - prev;
                if (actualWeight < 0.02) return 25;
                if (actualWeight < 0.05) return 15;
                if (actualWeight < 0.10) return 8;
                return 3;
            }
        }
        return 20; // Unknown process is suspicious
    }
}
