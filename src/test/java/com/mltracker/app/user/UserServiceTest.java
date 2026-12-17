package com.mltracker.app.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class UserServiceTest {

    @Autowired
    private UserApi userApi;

    @Test
    void shouldCreateUser() {

        User user = userApi.createUser(
            "kirill",
            "Kirill"
        );

        assertTrue(user.id() > 0);
        assertEquals("kirill", user.username());
        assertEquals("Kirill", user.displayName());
        assertNotNull(user.createdAt());
    }

    @Test
    void shouldFindUserById() {

        User created = userApi.createUser(
            "test_user",
            "Test User"
        );

        User found = userApi.findById(created.id())
            .orElseThrow();

        assertEquals(created, found);
    }

    @Test
    void shouldNormalizeUsername() {

        User user = userApi.createUser(
            "  ML_Engineer  ",
            "ML Engineer"
        );

        assertEquals("ml_engineer", user.username());
        assertTrue(
            userApi.findByUsername("ML_ENGINEER").isPresent()
        );
    }

    @Test
    void shouldRejectDuplicateUsername() {

        userApi.createUser("developer", "Developer");

        assertThrows(
            UsernameAlreadyExistsException.class,
            () -> userApi.createUser(
                "developer",
                "Another Developer"
            )
        );
    }

    @Test
    void shouldRejectInvalidUsername() {

        assertThrows(
            IllegalArgumentException.class,
            () -> userApi.createUser("a!", "Test")
        );
    }

    @Test
    void shouldReturnEmptyForUnknownUser() {

        assertTrue(
            userApi.findByUsername("unknown_user").isEmpty()
        );
    }
}