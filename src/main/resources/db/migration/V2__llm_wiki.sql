CREATE TABLE wiki_source (
    id CHAR(36) PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    source_type VARCHAR(40) NOT NULL,
    source_locator VARCHAR(500),
    content MEDIUMTEXT NOT NULL,
    content_hash CHAR(64) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    INDEX idx_wiki_source_hash (content_hash)
);

CREATE TABLE wiki_page (
    id CHAR(36) PRIMARY KEY,
    slug VARCHAR(160) NOT NULL UNIQUE,
    title VARCHAR(200) NOT NULL,
    latest_version INT NOT NULL,
    published_version INT,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
);

CREATE TABLE wiki_page_version (
    id CHAR(36) PRIMARY KEY,
    page_id CHAR(36) NOT NULL,
    version_number INT NOT NULL,
    content MEDIUMTEXT NOT NULL,
    status VARCHAR(20) NOT NULL,
    model_name VARCHAR(100) NOT NULL,
    prompt_version VARCHAR(80) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    published_at DATETIME(6),
    CONSTRAINT fk_wiki_version_page FOREIGN KEY (page_id) REFERENCES wiki_page(id),
    CONSTRAINT uq_wiki_page_version UNIQUE (page_id, version_number)
);

CREATE TABLE wiki_citation (
    id CHAR(36) PRIMARY KEY,
    page_version_id CHAR(36) NOT NULL,
    source_id CHAR(36) NOT NULL,
    quote_text TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_wiki_citation_version FOREIGN KEY (page_version_id) REFERENCES wiki_page_version(id),
    CONSTRAINT fk_wiki_citation_source FOREIGN KEY (source_id) REFERENCES wiki_source(id),
    INDEX idx_wiki_citation_version (page_version_id),
    INDEX idx_wiki_citation_source (source_id)
);
