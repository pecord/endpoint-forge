package com.endpointsecurity.pipeline.generator;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.util.List;

@FunctionalInterface
public interface EventDispatcher {

    DispatchResult dispatch(List<SecurityEvent> rawEvents);

    record DispatchResult(int processed, int filtered, int dropped) {}
}
