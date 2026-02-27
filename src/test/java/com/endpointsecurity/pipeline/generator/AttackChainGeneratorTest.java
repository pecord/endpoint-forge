package com.endpointsecurity.pipeline.generator;

import com.endpointsecurity.pipeline.domain.model.AttackChain;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AttackChainGeneratorTest {

    private final AttackChainGenerator generator = new AttackChainGenerator();

    @Test
    void shouldGenerateNonNullChain() {
        AttackChain chain = generator.generateChain();
        assertNotNull(chain);
        assertNotNull(chain.chainId());
        assertNotNull(chain.name());
        assertFalse(chain.stages().isEmpty());
    }

    @Test
    void shouldStartAtFirstStage() {
        AttackChain chain = generator.generateChain();
        assertEquals(0, chain.currentStageIndex());
        assertNotNull(chain.currentStage());
    }

    @Test
    void shouldAdvanceThroughStages() {
        AttackChain chain = generator.generateChain();
        int totalStages = chain.stages().size();

        for (int i = 0; i < totalStages; i++) {
            assertFalse(chain.isComplete());
            chain = chain.advance();
        }

        assertTrue(chain.isComplete());
    }

    @Test
    void shouldHaveFourStagesPerChain() {
        // Run multiple times to hit different templates
        for (int i = 0; i < 20; i++) {
            AttackChain chain = generator.generateChain();
            assertEquals(4, chain.stages().size(),
                    "Chain '" + chain.name() + "' should have 4 stages");
        }
    }
}
