package com.endpointsecurity.pipeline.pipeline.output;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.io.IOException;
import java.util.List;

public interface EventFileWriter {

    void init() throws IOException;

    void write(SecurityEvent event);

    default void writeBatch(List<SecurityEvent> events) {
        events.forEach(this::write);
    }

    void shutdown();

    String formatName();
}
