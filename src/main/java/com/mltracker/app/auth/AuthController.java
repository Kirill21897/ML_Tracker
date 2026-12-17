package com.mltracker.app.auth;

import com.mltracker.app.auth.dto.RegisterRequest;
import com.mltracker.app.user.User;
import com.mltracker.app.user.UserApi;
import com.mltracker.app.user.UsernameAlreadyExistsException;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final UserApi userApi;

    public AuthController(
            AuthService authService,
            UserApi userApi) {

        this.authService = authService;
        this.userApi = userApi;
    }

    @GetMapping("/csrf")
    public CsrfToken csrf(CsrfToken token) {
        return token;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public User register(
            @Valid @RequestBody RegisterRequest request) {

        return authService.register(
            request.username(),
            request.displayName(),
            request.password()
        );
    }

    @GetMapping("/me")
    public User me(Authentication authentication) {

        return userApi.findByUsername(
            authentication.getName()
        ).orElseThrow();
    }

    @ExceptionHandler(UsernameAlreadyExistsException.class)
    public ResponseEntity<Map<String, String>> handleDuplicate() {

        return ResponseEntity
            .status(HttpStatus.CONFLICT)
            .body(Map.of("error", "Username already exists"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleInvalidInput() {

        return ResponseEntity
            .badRequest()
            .body(Map.of("error", "Invalid input data"));
    }
}