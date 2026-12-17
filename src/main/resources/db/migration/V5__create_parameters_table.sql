CREATE TABLE run_parameters (
    run_id BIGINT NOT NULL,
    param_name VARCHAR(128) NOT NULL,
    param_value VARCHAR(4096) NOT NULL,

    created_at TIMESTAMP WITH TIME ZONE
        NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_run_parameters
        PRIMARY KEY (run_id, param_name),

    CONSTRAINT fk_parameters_run
        FOREIGN KEY (run_id)
        REFERENCES runs(id)
        ON DELETE CASCADE
);