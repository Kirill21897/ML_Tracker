package com.mltracker.app.user;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
public class UserService implements UserApi {

    private final UserRepository repository;

    UserService(UserRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public User createUser(
            String username,
            String displayName) {

        String normalizedUsername = normalize(username);

        if (!normalizedUsername.matches("[a-z0-9_]{3,32}")) {
            throw new IllegalArgumentException(
                "Username must contain 3-32 letters, digits or underscores"
            );
        }

        if (displayName == null
                || displayName.isBlank()
                || displayName.strip().length() > 80) {
            throw new IllegalArgumentException(
                "Invalid display name"
            );
        }

        try {
            repository.insert(
                normalizedUsername,
                displayName.strip()
            );
        } catch (DuplicateKeyException exception) {
            throw new UsernameAlreadyExistsException(
                normalizedUsername
            );
        }

        return repository.findByUsername(normalizedUsername)
            .orElseThrow();
    }

    @Override
    public Optional<User> findById(long id) {
        return repository.findById(id);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return repository.findByUsername(normalize(username));
    }

    private String normalize(String username) {
        if (username == null) {
            throw new IllegalArgumentException(
                "Username is required"
            );
        }

        return username.strip().toLowerCase(Locale.ROOT);
    }
}