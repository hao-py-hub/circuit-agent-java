CREATE TABLE validation_task (
    id CHAR(36) PRIMARY KEY,
    netlist TEXT NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    request_hash CHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL,
    result VARCHAR(255),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
);

CREATE TABLE outbox_event (
    id CHAR(36) PRIMARY KEY,
    task_id CHAR(36) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    published_at DATETIME(6),
    INDEX idx_outbox_pending (published_at, created_at)
);
