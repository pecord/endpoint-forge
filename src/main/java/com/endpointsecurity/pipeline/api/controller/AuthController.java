package com.endpointsecurity.pipeline.api.controller;

import com.endpointsecurity.pipeline.api.dto.request.AuthRequest;
import com.endpointsecurity.pipeline.api.dto.response.AuthResponse;
import com.endpointsecurity.pipeline.security.JwtTokenProvider;
import com.endpointsecurity.pipeline.security.UserDetailsServiceImpl;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Profile({"api", "default"})
@Tag(name = "Authentication", description = "JWT token generation")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;
    private final UserDetailsServiceImpl userDetailsService;

    public AuthController(
            AuthenticationManager authenticationManager,
            JwtTokenProvider tokenProvider,
            UserDetailsServiceImpl userDetailsService) {
        this.authenticationManager = authenticationManager;
        this.tokenProvider = tokenProvider;
        this.userDetailsService = userDetailsService;
    }

    @PostMapping("/token")
    @Operation(
            summary = "Generate JWT token",
            description = "Authenticate with username/password and receive a JWT token. "
                    + "Users: admin/admin123 (ADMIN role), analyst/analyst123 (ANALYST role)")
    public ResponseEntity<AuthResponse> authenticate(@Valid @RequestBody AuthRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));

        String role = userDetailsService.getRole(request.username());
        String token = tokenProvider.generateToken(authentication.getName(), role);

        return ResponseEntity.ok(new AuthResponse(token, role, tokenProvider.getExpirationMs() / 1000));
    }
}
