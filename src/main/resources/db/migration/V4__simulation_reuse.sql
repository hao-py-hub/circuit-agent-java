ALTER TABLE simulation_task ADD COLUMN fingerprint CHAR(64) NULL;
CREATE UNIQUE INDEX uq_simulation_fingerprint ON simulation_task (fingerprint);

CREATE TABLE simulation_request (
    id CHAR(36) PRIMARY KEY,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    request_hash CHAR(64) NOT NULL,
    task_id CHAR(36) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    INDEX idx_simulation_request_task (task_id),
    CONSTRAINT fk_simulation_request_task FOREIGN KEY (task_id) REFERENCES simulation_task(id)
);
