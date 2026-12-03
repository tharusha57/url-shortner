CREATE TABLE short_urls
(
    short_code  VARCHAR(8) PRIMARY KEY,
    url_hash    BYTEA       NOT NULL,
    original_url TEXT       NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_short_code_format
        CHECK (short_code ~ '^[0-9a-zA-Z]{8}$'),
    CONSTRAINT chk_url_hash_length
        CHECK (octet_length(url_hash) = 32)
);

-- Index the fixed-size digest rather than indexing a potentially long TEXT URL.
-- The application compares original_url as well, so a digest collision does not
-- incorrectly cause two different URLs to be treated as the same URL.
CREATE INDEX idx_short_urls_url_hash ON short_urls (url_hash);
