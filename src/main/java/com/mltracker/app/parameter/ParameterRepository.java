package com.mltracker.app.parameter;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
class ParameterRepository {

    private final JdbcTemplate jdbcTemplate;

    ParameterRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<Parameter> MAPPER =
        (rs, rowNum) -> new Parameter(
            rs.getLong("run_id"),
            rs.getString("param_name"),
            rs.getString("param_value"),
            rs.getObject(
                "created_at", OffsetDateTime.class
            ).toInstant()
        );

    void insert(
            long runId,
            String name,
            String value) {

        String sql = """
            INSERT INTO run_parameters
                (run_id, param_name, param_value)
            VALUES (?, ?, ?)
            """;

        jdbcTemplate.update(
            sql, runId, name, value
        );
    }

    Optional<Parameter> findByName(
            long runId,
            String name) {

        String sql = """
            SELECT *
            FROM run_parameters
            WHERE run_id = ? AND param_name = ?
            """;

        return jdbcTemplate.query(
            sql, MAPPER, runId, name
        ).stream().findFirst();
    }

    List<Parameter> findAllByRunId(long runId) {

        String sql = """
            SELECT *
            FROM run_parameters
            WHERE run_id = ?
            ORDER BY param_name
            """;

        return jdbcTemplate.query(
            sql, MAPPER, runId
        );
    }
}