package com.endpointsecurity.pipeline.api.dto.response;

public record AuthResponse(
        String token,
        String type,
        String role,
        long expiresIn
) {
    public AuthResponse(String token, String role, long expiresIn) {
        this(token, "Bearer", role, expiresIn);
    }
}
