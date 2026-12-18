CREATE TABLE artifacts (
    id VARCHAR(36) PRIMARY KEY,
    run_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    size_bytes BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE
        DEFAULT CURRENT_TIMESTAMP NOT NULL,

    CONSTRAINT fk_artifacts_run
        FOREIGN KEY (run_id)
        REFERENCES runs(id)
        ON DELETE CASCADE,

    CONSTRAINT uk_artifacts_run_filename
        UNIQUE (run_id, file_name),

    CONSTRAINT chk_artifacts_size
        CHECK (size_bytes > 0)
);