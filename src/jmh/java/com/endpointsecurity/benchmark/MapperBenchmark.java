package com.endpointsecurity.benchmark;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.pipeline.output.SecurityEventRecordMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;
import tools.jackson.databind.json.JsonMapper;

@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 2, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class MapperBenchmark {

    @State(Scope.Benchmark)
    public static class MapperState {

        SecurityEventRecordMapper mapper;
        JsonMapper jsonMapper;
        SecurityEvent nonAlertEvent;
        SecurityEvent alertEvent;
        Map<String, String> nonAlertFields;
        Map<String, String> alertFields;

        @Setup(Level.Trial)
        public void setup() {
            jsonMapper = JsonMapper.builder().build();
            mapper = new SecurityEventRecordMapper(jsonMapper);
            nonAlertEvent = BenchmarkFixtures.nonAlertEvent();
            alertEvent = BenchmarkFixtures.alertEvent();
            nonAlertFields = toStringMap(mapper.toRecord(nonAlertEvent));
            alertFields = toStringMap(mapper.toRecord(alertEvent));
        }

        private Map<String, String> toStringMap(Map<String, Object> record) {
            Map<String, String> fields = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : record.entrySet()) {
                Object value = entry.getValue();
                if (value instanceof Map) {
                    try {
                        fields.put(entry.getKey(), jsonMapper.writeValueAsString(value));
                    } catch (Exception e) {
                        fields.put(entry.getKey(), value.toString());
                    }
                } else {
                    fields.put(entry.getKey(), String.valueOf(value));
                }
            }
            return fields;
        }
    }

    @Benchmark
    public void toRecordNonAlert(MapperState state, Blackhole bh) {
        bh.consume(state.mapper.toRecord(state.nonAlertEvent));
    }

    @Benchmark
    public void toRecordAlert(MapperState state, Blackhole bh) {
        bh.consume(state.mapper.toRecord(state.alertEvent));
    }

    @Benchmark
    public void fromRecordNonAlert(MapperState state, Blackhole bh) {
        bh.consume(state.mapper.fromRecord(state.nonAlertFields));
    }

    @Benchmark
    public void fromRecordAlert(MapperState state, Blackhole bh) {
        bh.consume(state.mapper.fromRecord(state.alertFields));
    }

    @Benchmark
    public void toFieldMapRoundTrip(MapperState state, Blackhole bh) {
        Map<String, Object> record = state.mapper.toRecord(state.alertEvent);
        Map<String, String> fields = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : record.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Map) {
                try {
                    fields.put(entry.getKey(), state.jsonMapper.writeValueAsString(value));
                } catch (Exception e) {
                    fields.put(entry.getKey(), value.toString());
                }
            } else {
                fields.put(entry.getKey(), String.valueOf(value));
            }
        }
        bh.consume(fields);
    }
}
