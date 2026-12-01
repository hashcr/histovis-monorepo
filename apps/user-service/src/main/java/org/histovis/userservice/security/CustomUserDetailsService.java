package org.histovis.userservice.security;

import org.histovis.userservice.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import static org.histovis.userservice.utils.Constants.ADMIN_ROLE;
import static org.histovis.userservice.utils.Constants.USER_ROLE;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository repo;

    public CustomUserDetailsService(UserRepository repo) {
        this.repo = repo;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        var user = repo.findByUsernameIgnoreCase(username == null ? "" : username.trim())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        String[] roles = user.isAdmin()
                ? new String[]{USER_ROLE, ADMIN_ROLE}
                : new String[]{USER_ROLE};

        return org.springframework.security.core.userdetails.User
                .withUsername(user.getUsername())
                .password(user.getPassword())
                .disabled(!user.isActive())
                .roles(roles)
                .build();
    }
}
