package com.endpointsecurity.pipeline.api.controller;

import com.endpointsecurity.pipeline.api.advice.GlobalExceptionHandler;
import com.endpointsecurity.pipeline.api.dto.response.AlertListResponse;
import com.endpointsecurity.pipeline.api.dto.response.AlertResponse;
import com.endpointsecurity.pipeline.security.JwtTokenProvider;
import com.endpointsecurity.pipeline.service.AlertService;
import com.endpointsecurity.pipeline.service.AuditLogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.bean.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AlertController.class)
@Import(GlobalExceptionHandler.class)
class AlertControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AlertService alertService;

    @MockBean
    private JwtTokenProvider tokenProvider;

    @MockBean
    private AuditLogService auditLogService;

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturnAlerts() throws Exception {
        AlertResponse alert = new AlertResponse(
                "event-123", Instant.now(), "endpoint-001",
                "process_start", "user-001", "powershell.exe",
                85, "T1059.001 - Suspicious PowerShell execution",
                "T1059.001", "Execution", "chain-001",
                Map.of("processRarity", 25, "tacticSeverity", 20));

        when(alertService.getAlerts(any(), any()))
                .thenReturn(new AlertListResponse(List.of(alert), 1));

        mockMvc.perform(get("/api/v1/alerts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.alerts[0].alertScore").value(85))
                .andExpect(jsonPath("$.alerts[0].scoreBreakdown.processRarity").value(25))
                .andExpect(jsonPath("$.alerts[0].alertReason").value("T1059.001 - Suspicious PowerShell execution"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldFilterByMinScore() throws Exception {
        when(alertService.getAlerts(any(), eq(70)))
                .thenReturn(new AlertListResponse(List.of(), 0));

        mockMvc.perform(get("/api/v1/alerts").param("min_score", "70"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldRejectInvalidMinScore() throws Exception {
        mockMvc.perform(get("/api/v1/alerts").param("min_score", "150"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("min_score must be between 1 and 100"));
    }

    @Test
    @WithMockUser(roles = "ANALYST")
    void shouldDenyAnalystAccessToAlerts() throws Exception {
        mockMvc.perform(get("/api/v1/alerts"))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/alerts"))
                .andExpect(status().isUnauthorized());
    }
}
