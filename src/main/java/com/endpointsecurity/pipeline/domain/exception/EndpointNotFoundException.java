package com.endpointsecurity.pipeline.domain.exception;

public class EndpointNotFoundException extends RuntimeException {
    public EndpointNotFoundException(String endpointId) {
        super("Endpoint not found: " + endpointId);
    }
}
