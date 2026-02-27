package com.endpointsecurity.pipeline.security;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private final Map<String, UserRecord> users;

    public UserDetailsServiceImpl(PasswordEncoder passwordEncoder) {
        this.users = Map.of(
                "admin", new UserRecord("admin",
                        passwordEncoder.encode("admin123"), "ADMIN"),
                "analyst", new UserRecord("analyst",
                        passwordEncoder.encode("analyst123"), "ANALYST")
        );
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        UserRecord record = users.get(username);
        if (record == null) {
            throw new UsernameNotFoundException("User not found: " + username);
        }
        return new User(record.username(), record.password(),
                List.of(new SimpleGrantedAuthority("ROLE_" + record.role())));
    }

    public String getRole(String username) {
        UserRecord record = users.get(username);
        return record != null ? record.role() : null;
    }

    private record UserRecord(String username, String password, String role) {}
}
