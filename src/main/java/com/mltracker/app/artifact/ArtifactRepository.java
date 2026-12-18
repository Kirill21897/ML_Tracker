package com.mltracker.app.artifact;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class ArtifactRepository {

    private final JdbcTemplate jdbcTemplate;

    private static final RowMapper<Artifact> MAPPER =
            (rs, rowNum) -> new Artifact(
                    UUID.fromString(rs.getString("id")),
                    rs.getLong("run_id"),
                    rs.getString("file_name"),
                    rs.getLong("size_bytes"),
                    rs.getObject(
                            "created_at",
                            OffsetDateTime.class
                    ).toInstant()
            );

    ArtifactRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    void insert(
            UUID id,
            long runId,
            String fileName,
            long sizeBytes
    ) {
        jdbcTemplate.update("""
                INSERT INTO artifacts (
                    id,
                    run_id,
                    file_name,
                    size_bytes
                )
                VALUES (?, ?, ?, ?)
                """,
                id.toString(),
                runId,
                fileName,
                sizeBytes
        );
    }

    Optional<Artifact> findById(long runId, UUID id) {
        return jdbcTemplate.query("""
                SELECT *
                FROM artifacts
                WHERE run_id = ?
                  AND id = ?
                """,
                MAPPER,
                runId,
                id.toString()
        ).stream().findFirst();
    }

    Optional<Artifact> findByName(
            long runId,
            String fileName
    ) {
        return jdbcTemplate.query("""
                SELECT *
                FROM artifacts
                WHERE run_id = ?
                  AND file_name = ?
                """,
                MAPPER,
                runId,
                fileName
        ).stream().findFirst();
    }

    List<Artifact> findAllByRunId(long runId) {
        return jdbcTemplate.query("""
                SELECT *
                FROM artifacts
                WHERE run_id = ?
                ORDER BY created_at, id
                """,
                MAPPER,
                runId
        );
    }
}