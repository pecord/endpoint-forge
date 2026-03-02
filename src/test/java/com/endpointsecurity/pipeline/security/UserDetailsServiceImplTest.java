package com.endpointsecurity.pipeline.security;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class UserDetailsServiceImplTest {

    private UserDetailsServiceImpl service;
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        service = new UserDetailsServiceImpl(passwordEncoder, "adminPass", "analystPass");
    }

    @Test
    void loadAdminUserShouldReturnCorrectAuthorities() {
        UserDetails admin = service.loadUserByUsername("admin");

        assertEquals("admin", admin.getUsername());
        assertTrue(passwordEncoder.matches("adminPass", admin.getPassword()));
        assertTrue(admin.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())));
    }

    @Test
    void loadAnalystUserShouldReturnCorrectAuthorities() {
        UserDetails analyst = service.loadUserByUsername("analyst");

        assertEquals("analyst", analyst.getUsername());
        assertTrue(passwordEncoder.matches("analystPass", analyst.getPassword()));
        assertTrue(analyst.getAuthorities().stream().anyMatch(a -> "ROLE_ANALYST".equals(a.getAuthority())));
    }

    @Test
    void loadUnknownUserShouldThrow() {
        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("unknown"));
    }

    @Test
    void getRoleShouldReturnAdminForAdmin() {
        assertEquals("ADMIN", service.getRole("admin"));
    }

    @Test
    void getRoleShouldReturnAnalystForAnalyst() {
        assertEquals("ANALYST", service.getRole("analyst"));
    }

    @Test
    void getRoleShouldReturnNullForUnknownUser() {
        assertNull(service.getRole("unknown"));
    }
}
