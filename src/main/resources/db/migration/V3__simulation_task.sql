CREATE TABLE simulation_task (
    id CHAR(36) PRIMARY KEY,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    request_hash CHAR(64) NOT NULL,
    netlist TEXT NOT NULL,
    status VARCHAR(20) NOT NULL,
    run_id CHAR(36),
    engine_version VARCHAR(160),
    sample_count INT,
    cutoff_hz DOUBLE,
    netlist_sha256 CHAR(64),
    log_sha256 CHAR(64),
    gain_sha256 CHAR(64),
    error_message VARCHAR(500),
    started_at DATETIME(6),
    completed_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
);

CREATE TABLE simulation_outbox (
    id CHAR(36) PRIMARY KEY,
    task_id CHAR(36) NOT NULL,
    published_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    INDEX idx_simulation_outbox_pending (published_at, created_at)
);
