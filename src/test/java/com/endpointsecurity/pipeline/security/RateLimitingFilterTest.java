package com.endpointsecurity.pipeline.security;

import static org.junit.jupiter.api.Assertions.*;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitingFilterTest {

    private static final String CLIENT_A = "client-a.local";
    private static final String CLIENT_B = "client-b.local";
    private static final String PROXY_ADDR = "proxy.internal";
    private static final String REAL_CLIENT = "external-client.example.com";

    private RateLimitingFilter filter;

    @BeforeEach
    void setUp() {
        filter = new RateLimitingFilter(null, new SimpleMeterRegistry(), 60);
    }

    @Test
    void shouldPassRequestsUnderLimit() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/alerts");
        request.setRemoteAddr(CLIENT_A);
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean[] chainCalled = {false};
        FilterChain chain = (req, res) -> chainCalled[0] = true;

        filter.doFilterInternal(request, response, chain);

        assertTrue(chainCalled[0], "Filter chain should be called when under limit");
        assertEquals(200, response.getStatus());
    }

    @Test
    void shouldReturn429WhenLimitExceeded() throws ServletException, IOException {
        FilterChain chain = (req, res) -> {};

        // Exhaust the 60-request bucket
        for (int i = 0; i < 60; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/alerts");
            request.setRemoteAddr(CLIENT_B);
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilterInternal(request, response, chain);
        }

        // 61st request should be rate-limited
        MockHttpServletRequest blockedRequest = new MockHttpServletRequest("GET", "/api/v1/alerts");
        blockedRequest.setRemoteAddr(CLIENT_B);
        MockHttpServletResponse blockedResponse = new MockHttpServletResponse();
        filter.doFilterInternal(blockedRequest, blockedResponse, chain);

        assertEquals(429, blockedResponse.getStatus());
        String body = blockedResponse.getContentAsString();
        assertTrue(body.contains("Rate limit exceeded"), "Response body should contain rate limit message");
        assertTrue(body.contains("429"), "Response body should contain status code");
    }

    @Test
    void shouldUseXForwardedForWhenPresent() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/alerts");
        request.setRemoteAddr(PROXY_ADDR);
        request.addHeader("X-Forwarded-For", REAL_CLIENT + ", " + PROXY_ADDR);
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean[] chainCalled = {false};
        FilterChain chain = (req, res) -> chainCalled[0] = true;

        filter.doFilterInternal(request, response, chain);

        assertTrue(chainCalled[0]);

        // Exhaust a separate bucket keyed to the real client
        // while the proxy address retains its own bucket
        RateLimitingFilter tightFilter = new RateLimitingFilter(null, new SimpleMeterRegistry(), 1);
        MockHttpServletRequest proxiedRequest = new MockHttpServletRequest("GET", "/api/v1/alerts");
        proxiedRequest.setRemoteAddr(PROXY_ADDR);
        proxiedRequest.addHeader("X-Forwarded-For", REAL_CLIENT);
        tightFilter.doFilterInternal(proxiedRequest, new MockHttpServletResponse(), (req, res) -> {});

        // Second request from same forwarded client should be limited
        MockHttpServletResponse limitedResponse = new MockHttpServletResponse();
        proxiedRequest = new MockHttpServletRequest("GET", "/api/v1/alerts");
        proxiedRequest.setRemoteAddr(PROXY_ADDR);
        proxiedRequest.addHeader("X-Forwarded-For", REAL_CLIENT);
        tightFilter.doFilterInternal(proxiedRequest, limitedResponse, (req, res) -> {});
        assertEquals(429, limitedResponse.getStatus());

        // Direct request to proxy address (no forwarding header) should still pass
        MockHttpServletRequest directRequest = new MockHttpServletRequest("GET", "/api/v1/alerts");
        directRequest.setRemoteAddr(PROXY_ADDR);
        MockHttpServletResponse directResponse = new MockHttpServletResponse();
        tightFilter.doFilterInternal(directRequest, directResponse, (req, res) -> {});
        assertEquals(200, directResponse.getStatus());
    }

    @Test
    void shouldExemptSwaggerPath() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/swagger-ui/index.html");
        assertTrue(filter.shouldNotFilter(request), "/swagger-ui should be exempt from rate limiting");
    }

    @Test
    void shouldExemptActuatorPath() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");
        assertTrue(filter.shouldNotFilter(request), "/actuator should be exempt from rate limiting");
    }

    @Test
    void shouldNotExemptApiPaths() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/alerts");
        assertFalse(filter.shouldNotFilter(request), "/api paths should not be exempt");
    }
}
