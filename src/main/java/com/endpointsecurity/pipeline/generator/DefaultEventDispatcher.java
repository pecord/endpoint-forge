package com.endpointsecurity.pipeline.generator;

import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.ingestion.EventRouter;
import com.endpointsecurity.pipeline.pipeline.EventPipeline;
import com.endpointsecurity.pipeline.pipeline.output.EventFileWriter;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"ingest", "default"})
public class DefaultEventDispatcher implements EventDispatcher {

    private final EventPipeline pipeline;
    private final EventFileWriter fileWriter;
    private final EventRouter eventRouter;
    private final Map<EventType, Counter> generatedCounters;
    private final Counter alertsCounter;

    public DefaultEventDispatcher(
            EventPipeline pipeline, EventFileWriter fileWriter, EventRouter eventRouter, MeterRegistry meterRegistry) {
        this.pipeline = pipeline;
        this.fileWriter = fileWriter;
        this.eventRouter = eventRouter;

        this.generatedCounters = new EnumMap<>(EventType.class);
        for (EventType type : EventType.values()) {
            generatedCounters.put(
                    type, meterRegistry.counter("pipeline.events.generated", "event_type", type.getValue()));
        }
        this.alertsCounter = meterRegistry.counter("pipeline.events.alerts");
    }

    @Override
    public DispatchResult dispatch(List<SecurityEvent> rawEvents) {
        List<SecurityEvent> processed = new ArrayList<>();
        int filtered = 0;

        for (SecurityEvent raw : rawEvents) {
            Optional<SecurityEvent> result = pipeline.process(raw);
            if (result.isPresent()) {
                SecurityEvent event = result.get();
                processed.add(event);
                recordEventMetrics(event);
            } else {
                filtered++;
            }
        }

        if (!processed.isEmpty()) {
            fileWriter.writeBatch(processed);
            eventRouter.routeBatch(processed);
        }

        return new DispatchResult(processed.size(), filtered, 0);
    }

    private void recordEventMetrics(SecurityEvent event) {
        Counter typeCounter = generatedCounters.get(event.getEventType());
        if (typeCounter != null) {
            typeCounter.increment();
        }
        if (event.isAlert()) {
            alertsCounter.increment();
        }
    }
}
