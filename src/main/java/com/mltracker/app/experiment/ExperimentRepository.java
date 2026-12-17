package com.mltracker.app.experiment;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
class ExperimentRepository {

    private final JdbcTemplate jdbcTemplate;

    ExperimentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<Experiment> MAPPER =
        (rs, rowNum) -> new Experiment(
            rs.getLong("id"),
            rs.getLong("user_id"),
            rs.getString("name"),
            rs.getString("description"),
            rs.getObject(
                "created_at", OffsetDateTime.class
            ).toInstant(),
            rs.getObject(
                "updated_at", OffsetDateTime.class
            ).toInstant()
        );

    void insert(
            long userId,
            String name,
            String description) {

        String sql = """
            INSERT INTO experiments
                (user_id, name, description)
            VALUES (?, ?, ?)
            """;

        jdbcTemplate.update(
            sql, userId, name, description
        );
    }

    List<Experiment> findAllByUserId(long userId) {

        String sql = """
            SELECT *
            FROM experiments
            WHERE user_id = ?
            ORDER BY id DESC
            """;

        return jdbcTemplate.query(sql, MAPPER, userId);
    }

    Optional<Experiment> findById(
            long userId,
            long experimentId) {

        String sql = """
            SELECT *
            FROM experiments
            WHERE id = ? AND user_id = ?
            """;

        return jdbcTemplate.query(
            sql, MAPPER, experimentId, userId
        ).stream().findFirst();
    }

    Optional<Experiment> findByName(
            long userId,
            String name) {

        String sql = """
            SELECT *
            FROM experiments
            WHERE user_id = ? AND name = ?
            """;

        return jdbcTemplate.query(
            sql, MAPPER, userId, name
        ).stream().findFirst();
    }

    int update(
            long userId,
            long experimentId,
            String name,
            String description) {

        String sql = """
            UPDATE experiments
            SET name = ?,
                description = ?,
                updated_at = CURRENT_TIMESTAMP
            WHERE id = ? AND user_id = ?
            """;

        return jdbcTemplate.update(
            sql,
            name,
            description,
            experimentId,
            userId
        );
    }

    int delete(long userId, long experimentId) {

        String sql = """
            DELETE FROM experiments
            WHERE id = ? AND user_id = ?
            """;

        return jdbcTemplate.update(
            sql, experimentId, userId
        );
    }
}