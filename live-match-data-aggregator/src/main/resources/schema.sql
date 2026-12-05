CREATE TABLE IF NOT EXISTS matches (
    id VARCHAR(100) PRIMARY KEY,
    status VARCHAR(50) NOT NULL DEFAULT 'scheduled',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS provider_match_mapping (
    provider VARCHAR(50) NOT NULL,
    provider_match_id VARCHAR(100) NOT NULL,
    match_id VARCHAR(100) NOT NULL,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (provider, provider_match_id),
    FOREIGN KEY (match_id) REFERENCES matches(id)
);

CREATE INDEX IF NOT EXISTS idx_pmm_match ON provider_match_mapping(match_id);

CREATE TABLE IF NOT EXISTS provider_snapshots (
    match_id VARCHAR(100) NOT NULL,
    provider VARCHAR(50) NOT NULL,
    sequence INT NOT NULL,
    revision INT NOT NULL,
    status VARCHAR(50) NOT NULL,
    innings INT NOT NULL,
    runs INT NOT NULL,
    wickets INT NOT NULL,
    overs VARCHAR(20) NOT NULL,
    occurred_at VARCHAR(50),
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (match_id, provider)
);

CREATE TABLE IF NOT EXISTS provider_commentary (
    match_id VARCHAR(100) NOT NULL,
    provider VARCHAR(50) NOT NULL,
    ball_id VARCHAR(100) NOT NULL,
    sequence INT NOT NULL,
    revision INT NOT NULL,
    innings INT NOT NULL,
    over_num INT NOT NULL,
    ball INT NOT NULL,
    text VARCHAR(1000) NOT NULL,
    occurred_at VARCHAR(50),
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (match_id, provider, ball_id)
);

CREATE INDEX IF NOT EXISTS idx_pc_sequence ON provider_commentary(match_id, provider, sequence);

CREATE TABLE IF NOT EXISTS delivery_log (
    provider VARCHAR(50) NOT NULL,
    delivery_id VARCHAR(100) NOT NULL,
    processed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (provider, delivery_id)
);
