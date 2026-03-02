package com.endpointsecurity.pipeline.generator;

import static com.endpointsecurity.pipeline.domain.model.MitreAttackTechnique.*;

import com.endpointsecurity.pipeline.domain.model.AttackChain;
import com.endpointsecurity.pipeline.domain.model.MitreAttackTechnique;
import java.security.SecureRandom;
import java.util.List;
import java.util.Random;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"ingest", "default"})
public class AttackChainGenerator {

    private static final List<ChainTemplate> TEMPLATES = List.of(
            new ChainTemplate("Classic APT", List.of(T1082, T1059_001, T1003_001, T1048)),
            new ChainTemplate("Lateral Movement", List.of(T1059_003, T1055, T1021_001, T1547_001)),
            new ChainTemplate("Recon & Exfil", List.of(T1082, T1071_001, T1070_004, T1048)));

    private final Random random = new SecureRandom();

    public AttackChain generateChain() {
        ChainTemplate template = TEMPLATES.get(random.nextInt(TEMPLATES.size()));
        return AttackChain.create(template.name(), template.stages());
    }

    private record ChainTemplate(String name, List<MitreAttackTechnique> stages) {}
}
