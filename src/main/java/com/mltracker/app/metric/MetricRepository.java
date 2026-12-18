package com.mltracker.app.metric;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
class MetricRepository {

    private final JdbcTemplate jdbcTemplate;

    private static final RowMapper<Metric> MAPPER = (rs, rowNum) ->
            new Metric(
                    rs.getLong("run_id"),
                    rs.getString("metric_name"),
                    rs.getDouble("metric_value"),
                    rs.getLong("metric_step"),
                    rs.getObject(
                            "created_at",
                            OffsetDateTime.class
                    ).toInstant()
            );

    MetricRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    void insert(
            long runId,
            String name,
            double value,
            long step
    ) {
        jdbcTemplate.update("""
                INSERT INTO run_metrics (
                    run_id,
                    metric_name,
                    metric_value,
                    metric_step
                )
                VALUES (?, ?, ?, ?)
                """,
                runId,
                name,
                value,
                step
        );
    }

    Optional<Metric> findByNameAndStep(
            long runId,
            String name,
            long step
    ) {
        return jdbcTemplate.query("""
                SELECT *
                FROM run_metrics
                WHERE run_id = ?
                  AND metric_name = ?
                  AND metric_step = ?
                """,
                MAPPER,
                runId,
                name,
                step
        ).stream().findFirst();
    }

    List<Metric> findAllByRunId(long runId) {
        return jdbcTemplate.query("""
                SELECT *
                FROM run_metrics
                WHERE run_id = ?
                ORDER BY metric_name, metric_step
                """,
                MAPPER,
                runId
        );
    }

    List<Metric> findAllByName(long runId, String name) {
        return jdbcTemplate.query("""
                SELECT *
                FROM run_metrics
                WHERE run_id = ?
                  AND metric_name = ?
                ORDER BY metric_step
                """,
                MAPPER,
                runId,
                name
        );
    }

    List<Metric> findLatestByRunId(long runId) {
        return jdbcTemplate.query("""
                SELECT m.*
                FROM run_metrics m
                WHERE m.run_id = ?
                  AND NOT EXISTS (
                      SELECT 1
                      FROM run_metrics newer
                      WHERE newer.run_id = m.run_id
                        AND newer.metric_name = m.metric_name
                        AND newer.metric_step > m.metric_step
                  )
                ORDER BY m.metric_name
                """,
                MAPPER,
                runId
        );
    }
}