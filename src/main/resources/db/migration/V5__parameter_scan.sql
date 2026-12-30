CREATE TABLE experiment_batch (
    id CHAR(36) PRIMARY KEY,
    base_netlist TEXT NOT NULL,
    resistor_name VARCHAR(40) NOT NULL,
    target_cutoff_hz DOUBLE NOT NULL,
    max_concurrent INT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6),
    canceled_at DATETIME(6)
);

CREATE TABLE experiment_item (
    id CHAR(36) PRIMARY KEY,
    batch_id CHAR(36) NOT NULL,
    ordinal_number INT NOT NULL,
    resistance_ohm DOUBLE NOT NULL,
    netlist TEXT NOT NULL,
    task_id CHAR(36),
    created_at DATETIME(6) NOT NULL,
    UNIQUE KEY uq_experiment_item_order (batch_id, ordinal_number),
    INDEX idx_experiment_item_task (task_id),
    CONSTRAINT fk_experiment_item_batch FOREIGN KEY (batch_id) REFERENCES experiment_batch(id)
);
