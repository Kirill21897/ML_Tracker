package com.mltracker.app.auth;

import com.mltracker.app.user.User;
import com.mltracker.app.user.UserApi;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
class AuthUserDetailsService implements UserDetailsService {

    private final UserApi userApi;
    private final AuthRepository authRepository;

    AuthUserDetailsService(
            UserApi userApi,
            AuthRepository authRepository) {

        this.userApi = userApi;
        this.authRepository = authRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {

        User user = userApi.findByUsername(username)
            .orElseThrow(() ->
                new UsernameNotFoundException("User not found")
            );

        String passwordHash = authRepository
            .findPasswordHash(user.id())
            .orElseThrow(() ->
                new UsernameNotFoundException("User not found")
            );

        return org.springframework.security.core.userdetails.User
            .withUsername(user.username())
            .password(passwordHash)
            .roles("USER")
            .build();
    }
}