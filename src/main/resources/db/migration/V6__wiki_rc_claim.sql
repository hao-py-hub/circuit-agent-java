CREATE TABLE wiki_rc_claim (
    id CHAR(36) PRIMARY KEY,
    source_id CHAR(36) NOT NULL,
    page_version_id CHAR(36),
    resistance_ohm DOUBLE NOT NULL,
    capacitance_farad DOUBLE NOT NULL,
    cutoff_hz DOUBLE NOT NULL,
    quote_text VARCHAR(4000) NOT NULL,
    status VARCHAR(20) NOT NULL,
    related_claim_id CHAR(36),
    created_at DATETIME(6) NOT NULL,
    INDEX idx_wiki_rc_condition (resistance_ohm, capacitance_farad, created_at),
    CONSTRAINT fk_wiki_rc_source FOREIGN KEY (source_id) REFERENCES wiki_source(id)
);
