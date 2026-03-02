package com.endpointsecurity.pipeline.security;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@Profile({"api", "default"})
public class UserDetailsServiceImpl implements UserDetailsService {

    private final Map<String, UserRecord> users;

    public UserDetailsServiceImpl(
            PasswordEncoder passwordEncoder,
            @Value("${app.security.users.admin.password}") String adminPassword,
            @Value("${app.security.users.analyst.password}") String analystPassword) {
        this.users = Map.of(
                "admin", new UserRecord("admin", passwordEncoder.encode(adminPassword), "ADMIN"),
                "analyst", new UserRecord("analyst", passwordEncoder.encode(analystPassword), "ANALYST"));
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        UserRecord userRecord = users.get(username);
        if (userRecord == null) {
            throw new UsernameNotFoundException("User not found: " + username);
        }
        return new User(
                userRecord.username(),
                userRecord.password(),
                List.of(new SimpleGrantedAuthority("ROLE_" + userRecord.role())));
    }

    public String getRole(String username) {
        UserRecord userRecord = users.get(username);
        return userRecord != null ? userRecord.role() : null;
    }

    private record UserRecord(String username, String password, String role) {}
}
