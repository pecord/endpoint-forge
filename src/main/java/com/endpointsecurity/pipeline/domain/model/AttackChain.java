package com.endpointsecurity.pipeline.domain.model;

import java.util.List;
import java.util.UUID;

public record AttackChain(
        String chainId,
        String name,
        List<MitreAttackTechnique> stages,
        int currentStageIndex
) {
    public static AttackChain create(String name, List<MitreAttackTechnique> stages) {
        return new AttackChain(UUID.randomUUID().toString(), name, stages, 0);
    }

    public MitreAttackTechnique currentStage() {
        return stages.get(currentStageIndex);
    }

    public AttackChain advance() {
        return new AttackChain(chainId, name, stages, currentStageIndex + 1);
    }

    public boolean isComplete() {
        return currentStageIndex >= stages.size();
    }
}
