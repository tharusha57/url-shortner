package com.example.urlshortener.repository;

import com.example.urlshortener.model.UrlMapping;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class UrlRepository {

    private static final RowMapper<UrlMapping> URL_MAPPING_ROW_MAPPER = (resultSet, rowNum) ->
            new UrlMapping(
                    resultSet.getString("short_code"),
                    resultSet.getString("original_url"),
                    resultSet.getObject("created_at", OffsetDateTime.class).toInstant()
            );

    private final JdbcTemplate jdbcTemplate;

    public UrlRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Serializes creation attempts for the same URL hash until the surrounding
     * transaction commits or rolls back. This makes "one URL -> one code" safe
     * when multiple application instances receive the same URL concurrently.
     */
    public void acquireUrlCreationLock(long lockKey) {
        jdbcTemplate.query(
                "SELECT pg_advisory_xact_lock(?)",
                (ResultSetExtractor<Void>) resultSet -> {
                    resultSet.next(); // Executing the SELECT acquires the transaction-scoped lock.
                    return null;
                },
                lockKey
        );
    }

    public Optional<UrlMapping> findByUrlHashAndOriginalUrl(byte[] urlHash, String originalUrl) {
        String sql = """
                SELECT short_code, original_url, created_at
                FROM short_urls
                WHERE url_hash = ? AND original_url = ?
                LIMIT 1
                """;

        return first(jdbcTemplate.query(sql, URL_MAPPING_ROW_MAPPER, urlHash, originalUrl));
    }

    /**
     * Inserts only when the generated short code is free. The database primary
     * key is the final protection against collisions across application nodes.
     */
    public Optional<UrlMapping> insertIfShortCodeAvailable(
            String shortCode,
            byte[] urlHash,
            String originalUrl
    ) {
        String sql = """
                INSERT INTO short_urls (short_code, url_hash, original_url)
                VALUES (?, ?, ?)
                ON CONFLICT (short_code) DO NOTHING
                RETURNING short_code, original_url, created_at
                """;

        return first(jdbcTemplate.query(sql, URL_MAPPING_ROW_MAPPER, shortCode, urlHash, originalUrl));
    }

    public Optional<UrlMapping> findByShortCode(String shortCode) {
        String sql = """
                SELECT short_code, original_url, created_at
                FROM short_urls
                WHERE short_code = ?
                """;

        return first(jdbcTemplate.query(sql, URL_MAPPING_ROW_MAPPER, shortCode));
    }

    private Optional<UrlMapping> first(List<UrlMapping> rows) {
        return rows.stream().findFirst();
    }
}
