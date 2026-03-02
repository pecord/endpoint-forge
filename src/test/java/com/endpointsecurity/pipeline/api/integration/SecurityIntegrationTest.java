package com.endpointsecurity.pipeline.api.integration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.endpointsecurity.pipeline.api.advice.GlobalExceptionHandler;
import com.endpointsecurity.pipeline.api.controller.AlertController;
import com.endpointsecurity.pipeline.api.controller.AuthController;
import com.endpointsecurity.pipeline.api.controller.SummaryController;
import com.endpointsecurity.pipeline.api.dto.response.AlertListResponse;
import com.endpointsecurity.pipeline.api.dto.response.FleetSummaryResponse;
import com.endpointsecurity.pipeline.config.TestMetricsConfig;
import com.endpointsecurity.pipeline.security.JwtTokenProvider;
import com.endpointsecurity.pipeline.security.SecurityConfig;
import com.endpointsecurity.pipeline.security.UserDetailsServiceImpl;
import com.endpointsecurity.pipeline.service.AlertService;
import com.endpointsecurity.pipeline.service.AuditLogService;
import com.endpointsecurity.pipeline.service.SummaryService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({AuthController.class, AlertController.class, SummaryController.class})
@Import({GlobalExceptionHandler.class, SecurityConfig.class, JwtTokenProvider.class, TestMetricsConfig.class})
@SuppressWarnings("PMD.ExcessiveImports") // Integration test wires multiple controllers + Spring Security
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider tokenProvider;

    @MockitoBean
    private AuthenticationManager authenticationManager;

    @MockitoBean
    private UserDetailsServiceImpl userDetailsService;

    @MockitoBean
    private AlertService alertService;

    @MockitoBean
    private SummaryService summaryService;

    @MockitoBean
    @SuppressWarnings("UnusedVariable") // Required by Spring Security test context
    private AuditLogService auditLogService;

    @Test
    void shouldReturnTokenForValidCredentials() throws Exception {
        Authentication auth = new UsernamePasswordAuthenticationToken(
                "admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(userDetailsService.getRole("admin")).thenReturn("ADMIN");

        mockMvc.perform(post("/api/v1/auth/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.type").value("Bearer"))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void shouldAllowAdminToAccessAlerts() throws Exception {
        String token = tokenProvider.generateToken("admin", "ADMIN");
        when(alertService.getAlerts(any(), any(), anyInt(), anyInt()))
                .thenReturn(new AlertListResponse(List.of(), 0, 20, 0));

        mockMvc.perform(get("/api/v1/alerts").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void shouldDenyAnalystAccessToAlerts() throws Exception {
        String token = tokenProvider.generateToken("analyst", "ANALYST");

        mockMvc.perform(get("/api/v1/alerts").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldAllowAnalystToAccessSummary() throws Exception {
        String token = tokenProvider.generateToken("analyst", "ANALYST");
        when(summaryService.getFleetSummary())
                .thenReturn(new FleetSummaryResponse(0, 0, 0, List.of(), List.of(), List.of()));

        mockMvc.perform(get("/api/v1/summary").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void shouldReturnUnauthorizedWithoutToken() throws Exception {
        mockMvc.perform(get("/api/v1/summary")).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturnUnauthorizedWithInvalidToken() throws Exception {
        mockMvc.perform(get("/api/v1/summary").header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
    }
}
