package com.endpointsecurity.pipeline.domain.model;

import java.util.List;

@SuppressWarnings("java:S1192") // Tactic name repetition across enum constants is inherent to enum design
public enum MitreAttackTechnique {
    T1059_001(
            "T1059.001",
            "Execution",
            "Command and Scripting Interpreter: PowerShell",
            List.of("powershell.exe"),
            70,
            "Suspicious PowerShell execution with encoded command bypass"),

    T1059_003(
            "T1059.003",
            "Execution",
            "Command and Scripting Interpreter: Windows Command Shell",
            List.of("cmd.exe"),
            50,
            "Windows Command Shell spawned with suspicious arguments"),

    T1003_001(
            "T1003.001",
            "Credential Access",
            "OS Credential Dumping: LSASS Memory",
            List.of("mimikatz.exe", "procdump.exe"),
            90,
            "Credential dumping pattern: LSASS memory access detected"),

    T1055(
            "T1055",
            "Defense Evasion",
            "Process Injection",
            List.of("explorer.exe", "lsass.exe"),
            80,
            "Process injection into explorer.exe from unsigned binary"),

    T1082(
            "T1082",
            "Discovery",
            "System Information Discovery",
            List.of("systeminfo.exe", "whoami.exe", "hostname.exe"),
            35,
            "System reconnaissance commands executed in rapid succession"),

    T1021_001(
            "T1021.001",
            "Lateral Movement",
            "Remote Services: RDP",
            List.of("mstsc.exe", "psexec.exe"),
            75,
            "Lateral movement via remote service execution detected"),

    T1048(
            "T1048",
            "Exfiltration",
            "Exfiltration Over Alternative Protocol",
            List.of("curl.exe", "certutil.exe", "bitsadmin.exe"),
            85,
            "Data exfiltration over alternative protocol detected"),

    T1071_001(
            "T1071.001",
            "Command and Control",
            "Application Layer Protocol: Web",
            List.of("chrome.exe", "firefox.exe"),
            60,
            "Suspicious C2 beacon pattern over HTTP/S detected"),

    T1547_001(
            "T1547.001",
            "Persistence",
            "Boot or Logon Autostart Execution: Registry Run Keys",
            List.of("reg.exe", "regedit.exe"),
            70,
            "Registry persistence mechanism installed via Run key modification"),

    T1070_004(
            "T1070.004",
            "Defense Evasion",
            "Indicator Removal: File Deletion",
            List.of("del.exe", "eraser.exe"),
            55,
            "Anti-forensic file deletion of security logs detected"),

    T1036(
            "T1036",
            "Defense Evasion",
            "Masquerading",
            List.of("svchst.exe", "csrss.exe"),
            65,
            "Process masquerading as legitimate system binary from unusual path"),

    T1105(
            "T1105",
            "Command and Control",
            "Ingress Tool Transfer",
            List.of("certutil.exe", "bitsadmin.exe", "powershell.exe"),
            75,
            "Remote tool download via living-off-the-land binary");

    private final String techniqueId;
    private final String tactic;
    private final String name;

    @SuppressWarnings("ImmutableEnumChecker") // List.of() returns an unmodifiable list
    private final List<String> associatedProcesses;

    private final int baseSeverity;
    private final String alertReasonTemplate;

    MitreAttackTechnique(
            String techniqueId,
            String tactic,
            String name,
            List<String> associatedProcesses,
            int baseSeverity,
            String alertReasonTemplate) {
        this.techniqueId = techniqueId;
        this.tactic = tactic;
        this.name = name;
        this.associatedProcesses = associatedProcesses;
        this.baseSeverity = baseSeverity;
        this.alertReasonTemplate = alertReasonTemplate;
    }

    public String getTechniqueId() {
        return techniqueId;
    }

    public String getTactic() {
        return tactic;
    }

    public String getName() {
        return name;
    }

    public List<String> getAssociatedProcesses() {
        return associatedProcesses;
    }

    public int getBaseSeverity() {
        return baseSeverity;
    }

    public String getAlertReasonTemplate() {
        return alertReasonTemplate;
    }

    public String formatAlertReason() {
        return techniqueId + " - " + alertReasonTemplate;
    }

    public static int tacticSeverityWeight(String tactic) {
        return switch (tactic) {
            case "Exfiltration" -> 25;
            case "Credential Access" -> 23;
            case "Command and Control" -> 20;
            case "Lateral Movement" -> 18;
            case "Defense Evasion" -> 15;
            case "Persistence" -> 14;
            case "Execution" -> 12;
            case "Discovery" -> 8;
            default -> 10;
        };
    }
}
