package com.mltracker.app.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
class AuthRepository {

    private final JdbcTemplate jdbcTemplate;

    AuthRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    void saveCredentials(long userId, String passwordHash) {

        String sql = """
            INSERT INTO credentials (user_id, password_hash)
            VALUES (?, ?)
            """;

        jdbcTemplate.update(sql, userId, passwordHash);
    }

    Optional<String> findPasswordHash(long userId) {

        String sql = """
            SELECT password_hash
            FROM credentials
            WHERE user_id = ?
            """;

        return jdbcTemplate.query(
            sql,
            (rs, rowNum) -> rs.getString("password_hash"),
            userId
        ).stream().findFirst();
    }
}