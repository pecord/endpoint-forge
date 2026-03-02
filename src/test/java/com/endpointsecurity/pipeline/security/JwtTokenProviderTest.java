package com.endpointsecurity.pipeline.security;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class JwtTokenProviderTest {

    private static final String SECRET = "test-jwt-secret-key-for-hmac-sha256-algorithm-minimum-256-bits-long";

    @Test
    void shouldGenerateAndValidateToken() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, 3_600_000);
        String token = provider.generateToken("admin", "ADMIN");

        assertTrue(provider.validateToken(token));
    }

    @Test
    void shouldExtractUsernameFromToken() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, 3_600_000);
        String token = provider.generateToken("analyst_user", "ANALYST");

        assertEquals("analyst_user", provider.getUsernameFromToken(token));
    }

    @Test
    void shouldExtractRoleFromToken() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, 3_600_000);
        String token = provider.generateToken("admin", "ADMIN");

        assertEquals("ADMIN", provider.getRoleFromToken(token));
    }

    @Test
    @SuppressWarnings("java:S2925") // Sleep needed to test token expiration
    void shouldRejectExpiredToken() throws InterruptedException {
        // 1ms expiry — token will be expired by the time we validate
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, 1);
        String token = provider.generateToken("admin", "ADMIN");

        Thread.sleep(50);

        assertFalse(provider.validateToken(token));
    }

    @Test
    void shouldRejectTamperedToken() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, 3_600_000);
        String token = provider.generateToken("admin", "ADMIN");

        // Replace the signature portion (after last '.') with a different value
        String[] parts = token.split("\\.");
        parts[2] = "AAAA_tampered_signature_AAAA";
        String tampered = String.join(".", parts);

        assertFalse(provider.validateToken(tampered));
    }

    @Test
    void shouldRejectGarbageToken() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, 3_600_000);

        assertFalse(provider.validateToken("not-a-jwt"));
        assertFalse(provider.validateToken(""));
    }
}
