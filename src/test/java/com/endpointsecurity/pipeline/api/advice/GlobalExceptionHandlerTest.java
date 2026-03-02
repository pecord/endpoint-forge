package com.endpointsecurity.pipeline.api.advice;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.endpointsecurity.pipeline.api.dto.response.ErrorResponse;
import com.endpointsecurity.pipeline.domain.exception.EndpointNotFoundException;
import com.endpointsecurity.pipeline.domain.exception.InvalidParameterException;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;
    private HttpServletRequest request;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
        request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/api/v1/test");
    }

    @Test
    void handleNotFoundShouldReturn404() {
        ResponseEntity<ErrorResponse> response = handler.handleNotFound(new EndpointNotFoundException("ep-1"), request);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals(404, response.getBody().status());
        assertEquals("Not Found", response.getBody().error());
        assertTrue(response.getBody().message().contains("ep-1"));
    }

    @Test
    void handleBadRequestShouldReturn400() {
        ResponseEntity<ErrorResponse> response =
                handler.handleBadRequest(new InvalidParameterException("bad param"), request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(400, response.getBody().status());
        assertEquals("bad param", response.getBody().message());
    }

    @Test
    void handleTypeMismatchShouldReturn400() {
        MethodArgumentTypeMismatchException ex = mock(MethodArgumentTypeMismatchException.class);
        when(ex.getName()).thenReturn("min_score");
        when(ex.getValue()).thenReturn("abc");

        ResponseEntity<ErrorResponse> response = handler.handleTypeMismatch(ex, request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertTrue(response.getBody().message().contains("min_score"));
        assertTrue(response.getBody().message().contains("abc"));
    }

    @Test
    void handleUnreadableShouldReturn400() {
        HttpMessageNotReadableException ex = mock(HttpMessageNotReadableException.class);

        ResponseEntity<ErrorResponse> response = handler.handleUnreadable(ex, request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("Malformed request body", response.getBody().message());
    }

    @Test
    void handleAccessDeniedShouldReturn403() {
        ResponseEntity<ErrorResponse> response =
                handler.handleAccessDenied(new AccessDeniedException("denied"), request);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertEquals(403, response.getBody().status());
        assertTrue(response.getBody().message().contains("insufficient permissions"));
    }

    @Test
    void handleGeneralShouldReturn500() {
        when(request.getMethod()).thenReturn("GET");

        ResponseEntity<ErrorResponse> response = handler.handleGeneral(new RuntimeException("unexpected"), request);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(500, response.getBody().status());
        assertEquals("An unexpected error occurred", response.getBody().message());
    }

    @Test
    void allHandlersShouldIncludeRequestPath() {
        ResponseEntity<ErrorResponse> response = handler.handleNotFound(new EndpointNotFoundException("ep-1"), request);

        assertEquals("/api/v1/test", response.getBody().path());
    }
}
