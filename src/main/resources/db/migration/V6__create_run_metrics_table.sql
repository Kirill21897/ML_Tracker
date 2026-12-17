CREATE TABLE run_metrics (
    run_id BIGINT NOT NULL,
    metric_name VARCHAR(128) NOT NULL,
    metric_value DOUBLE PRECISION NOT NULL,
    metric_step BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE
        DEFAULT CURRENT_TIMESTAMP NOT NULL,

    PRIMARY KEY (run_id, metric_name, metric_step),

    CONSTRAINT fk_run_metrics_run
        FOREIGN KEY (run_id)
        REFERENCES runs(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_metric_step
        CHECK (metric_step >= 0)
);