package com.mltracker.app.auth;

import com.mltracker.app.user.User;
import com.mltracker.app.user.UserApi;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

@Service
public class AuthService {

    private final UserApi userApi;
    private final AuthRepository authRepository;
    private final PasswordEncoder passwordEncoder;

    AuthService(
            UserApi userApi,
            AuthRepository authRepository,
            PasswordEncoder passwordEncoder) {

        this.userApi = userApi;
        this.authRepository = authRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User register(
            String username,
            String displayName,
            String password) {

        validatePassword(password);

        String passwordHash = passwordEncoder.encode(password);

        User user = userApi.createUser(
            username,
            displayName
        );

        authRepository.saveCredentials(
            user.id(),
            passwordHash
        );

        return user;
    }

    private void validatePassword(String password) {

        if (password == null
                || password.isBlank()
                || password.length() < 12
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {

            throw new IllegalArgumentException(
                "Invalid password length"
            );
        }
    }
}