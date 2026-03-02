package com.endpointsecurity.pipeline.generator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.endpointsecurity.pipeline.config.GeneratorProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EventGeneratorBatchTest {

    @Mock
    private EventDispatcher dispatcher;

    private EventGenerator generator;
    private SimpleMeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        GeneratorProperties properties = new GeneratorProperties();
        properties.setEndpointCount(2);
        properties.setEventsPerBatch(4);
        properties.setAlertPercentage(3);

        ProcessNameProvider processNameProvider = new ProcessNameProvider();
        AlertScoreCalculator alertScoreCalculator = new AlertScoreCalculator(processNameProvider);
        AttackChainGenerator attackChainGenerator = new AttackChainGenerator();
        meterRegistry = new SimpleMeterRegistry();

        generator = new EventGenerator(
                properties, processNameProvider, alertScoreCalculator, attackChainGenerator, dispatcher, meterRegistry);
    }

    @Test
    void initShouldCreateSimulators() {
        generator.init();

        List<String> endpointIds = generator.getEndpointIds();
        assertEquals(2, endpointIds.size());
        assertNotEquals(endpointIds.get(0), endpointIds.get(1));
    }

    @Test
    void generateBatchShouldDelegateToDispatcher() {
        generator.init();

        when(dispatcher.dispatch(any())).thenReturn(new EventDispatcher.DispatchResult(4, 0, 0));

        generator.generateBatch();

        verify(dispatcher).dispatch(argThat(events -> events.size() == 4));
    }

    @Test
    void generateBatchShouldRecordBatchSizeFromDispatchResult() {
        generator.init();

        when(dispatcher.dispatch(any())).thenReturn(new EventDispatcher.DispatchResult(3, 1, 0));

        generator.generateBatch();

        double batchSize = meterRegistry.find("pipeline.batch.size").summary().totalAmount();
        assertEquals(3.0, batchSize);
    }

    @Test
    void generateBatchShouldHandleAllFiltered() {
        generator.init();

        when(dispatcher.dispatch(any())).thenReturn(new EventDispatcher.DispatchResult(0, 4, 0));

        generator.generateBatch();

        verify(dispatcher).dispatch(argThat(events -> events.size() == 4));
        double batchSize = meterRegistry.find("pipeline.batch.size").summary().totalAmount();
        assertEquals(0.0, batchSize);
    }

    @Test
    void getEndpointIdsShouldReturnEmptyBeforeInit() {
        assertTrue(generator.getEndpointIds().isEmpty());
    }
}
