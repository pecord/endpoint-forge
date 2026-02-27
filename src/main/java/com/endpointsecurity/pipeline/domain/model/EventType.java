package com.endpointsecurity.pipeline.domain.model;

public enum EventType {
    PROCESS_START("process_start"),
    FILE_ACCESS("file_access"),
    NETWORK_CONNECTION("network_connection");

    private final String value;

    EventType(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static EventType fromValue(String value) {
        for (EventType type : values()) {
            if (type.value.equalsIgnoreCase(value)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown event type: " + value);
    }
}
