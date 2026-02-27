package com.endpointsecurity.pipeline.api.controller;

import com.endpointsecurity.pipeline.api.advice.GlobalExceptionHandler;
import com.endpointsecurity.pipeline.api.dto.response.EndpointSummaryResponse;
import com.endpointsecurity.pipeline.api.dto.response.EventTypeBreakdown;
import com.endpointsecurity.pipeline.api.dto.response.FleetSummaryResponse;
import com.endpointsecurity.pipeline.domain.exception.EndpointNotFoundException;
import com.endpointsecurity.pipeline.security.JwtTokenProvider;
import com.endpointsecurity.pipeline.service.AuditLogService;
import com.endpointsecurity.pipeline.service.SummaryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.bean.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(SummaryController.class)
@Import(GlobalExceptionHandler.class)
class SummaryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SummaryService summaryService;

    @MockBean
    private JwtTokenProvider tokenProvider;

    @MockBean
    private AuditLogService auditLogService;

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturnEndpointSummary() throws Exception {
        String endpointId = "test-endpoint-001";
        EndpointSummaryResponse response = new EndpointSummaryResponse(
                endpointId, 150, "chrome.exe",
                List.of(new EventTypeBreakdown("process_start", 80),
                        new EventTypeBreakdown("file_access", 70)));

        when(summaryService.getEndpointSummary(endpointId)).thenReturn(response);

        mockMvc.perform(get("/api/v1/summary/{endpointId}", endpointId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endpointId").value(endpointId))
                .andExpect(jsonPath("$.totalEvents").value(150))
                .andExpect(jsonPath("$.mostFrequentProcess").value("chrome.exe"))
                .andExpect(jsonPath("$.eventTypeCounts").isArray());
    }

    @Test
    @WithMockUser(roles = "ANALYST")
    void shouldAllowAnalystAccessToSummary() throws Exception {
        String endpointId = "test-endpoint-002";
        EndpointSummaryResponse response = new EndpointSummaryResponse(
                endpointId, 50, "java.exe", List.of());

        when(summaryService.getEndpointSummary(endpointId)).thenReturn(response);

        mockMvc.perform(get("/api/v1/summary/{endpointId}", endpointId))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn404ForUnknownEndpoint() throws Exception {
        String endpointId = "nonexistent";
        when(summaryService.getEndpointSummary(endpointId))
                .thenThrow(new EndpointNotFoundException(endpointId));

        mockMvc.perform(get("/api/v1/summary/{endpointId}", endpointId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Endpoint not found: " + endpointId));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturnFleetSummary() throws Exception {
        FleetSummaryResponse response = new FleetSummaryResponse(
                5, 1200, 35, List.of(), List.of());

        when(summaryService.getFleetSummary()).thenReturn(response);

        mockMvc.perform(get("/api/v1/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEndpoints").value(5))
                .andExpect(jsonPath("$.totalEvents").value(1200))
                .andExpect(jsonPath("$.totalAlerts").value(35));
    }

    @Test
    void shouldRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/summary/test-endpoint"))
                .andExpect(status().isUnauthorized());
    }
}
