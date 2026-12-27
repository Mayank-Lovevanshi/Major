CREATE TABLE pipeline_execution_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    run_id BIGINT NOT NULL,
    company_id BIGINT NULL,
    stage VARCHAR(30) NOT NULL,
    level VARCHAR(10) NOT NULL,
    message VARCHAR(2000) NOT NULL,
    duration_ms BIGINT NULL,
    created_at TIMESTAMP NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_pipeline_log_run_created (run_id, created_at, id),
    INDEX idx_pipeline_log_run_level (run_id, level)
);
