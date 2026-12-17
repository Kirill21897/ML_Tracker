package com.mltracker.app.user;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

@Repository
class UserRepository {

    private final JdbcTemplate jdbcTemplate;

    UserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<User> USER_MAPPER =
        (rs, rowNum) -> new User(
            rs.getLong("id"),
            rs.getString("username"),
            rs.getString("display_name"),
            rs.getObject(
                "created_at",
                OffsetDateTime.class
            ).toInstant()
        );

    void insert(String username, String displayName) {
        String sql = """
            INSERT INTO users (username, display_name)
            VALUES (?, ?)
            """;

        jdbcTemplate.update(sql, username, displayName);
    }

    Optional<User> findById(long id) {
        String sql = """
            SELECT id, username, display_name, created_at
            FROM users
            WHERE id = ?
            """;

        return jdbcTemplate.query(sql, USER_MAPPER, id)
            .stream()
            .findFirst();
    }

    Optional<User> findByUsername(String username) {
        String sql = """
            SELECT id, username, display_name, created_at
            FROM users
            WHERE username = ?
            """;

        return jdbcTemplate.query(sql, USER_MAPPER, username)
            .stream()
            .findFirst();
    }
}