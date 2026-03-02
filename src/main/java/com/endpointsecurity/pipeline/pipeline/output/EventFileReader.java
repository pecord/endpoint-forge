package com.endpointsecurity.pipeline.pipeline.output;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;

public interface EventFileReader {

    SecurityEvent parseLine(String line);

    String formatName();
}
