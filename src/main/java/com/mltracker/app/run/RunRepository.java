package com.mltracker.app.run;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
class RunRepository {

    private final JdbcTemplate jdbcTemplate;
    private final SimpleJdbcInsert runInsert;

    RunRepository(JdbcTemplate jdbcTemplate) {

        this.jdbcTemplate = jdbcTemplate;

        this.runInsert = new SimpleJdbcInsert(jdbcTemplate)
            .withTableName("runs")
            .usingColumns("experiment_id", "name")
            .usingGeneratedKeyColumns("id");
    }

    private static final RowMapper<Run> MAPPER =
        (rs, rowNum) -> {

            OffsetDateTime endedAt = rs.getObject(
                "ended_at", OffsetDateTime.class
            );

            return new Run(
                rs.getLong("id"),
                rs.getLong("experiment_id"),
                rs.getString("name"),
                RunStatus.valueOf(rs.getString("status")),
                rs.getObject(
                    "started_at", OffsetDateTime.class
                ).toInstant(),
                endedAt == null ? null : endedAt.toInstant()
            );
        };

    long insert(long experimentId, String name) {

        Number id = runInsert.executeAndReturnKey(
            Map.of(
                "experiment_id", experimentId,
                "name", name
            )
        );

        return id.longValue();
    }

    Optional<Run> findById(long runId) {

        String sql = """
            SELECT *
            FROM runs
            WHERE id = ?
            """;

        return jdbcTemplate.query(sql, MAPPER, runId)
            .stream()
            .findFirst();
    }

    List<Run> findAllByExperimentId(long experimentId) {

        String sql = """
            SELECT *
            FROM runs
            WHERE experiment_id = ?
            ORDER BY id DESC
            """;

        return jdbcTemplate.query(
            sql, MAPPER, experimentId
        );
    }

    int updateStatus(long runId, RunStatus status) {

        String sql = """
            UPDATE runs
            SET status = ?,
                ended_at = CURRENT_TIMESTAMP
            WHERE id = ?
              AND status = 'RUNNING'
            """;

        return jdbcTemplate.update(
            sql, status.name(), runId
        );
    }

    Optional<Run> findByIdForUpdate(long runId) {

    String sql = """
        SELECT *
        FROM runs
        WHERE id = ?
        FOR UPDATE
        """;

    return jdbcTemplate.query(sql, MAPPER, runId)
        .stream()
        .findFirst();
}
}