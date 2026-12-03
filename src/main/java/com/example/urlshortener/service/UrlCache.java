package com.example.urlshortener.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

@Component
public class UrlCache {

    private static final Logger log = LoggerFactory.getLogger(UrlCache.class);
    private static final String KEY_PREFIX = "url-shortener:code:";

    private final StringRedisTemplate redisTemplate;
    private final Duration ttl;

    public UrlCache(
            StringRedisTemplate redisTemplate,
            @Value("${app.cache.ttl-seconds:86400}") long ttlSeconds
    ) {
        this.redisTemplate = redisTemplate;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    public Optional<String> get(String shortCode) {
        try {
            return Optional.ofNullable(redisTemplate.opsForValue().get(key(shortCode)));
        } catch (DataAccessException exception) {
            // Redis is an optimization. A cache outage must not stop database-backed redirects.
            log.warn("Redis read failed for short code {}. Falling back to PostgreSQL.", shortCode, exception);
            return Optional.empty();
        }
    }

    public void put(String shortCode, String originalUrl) {
        try {
            redisTemplate.opsForValue().set(key(shortCode), originalUrl, ttl);
        } catch (DataAccessException exception) {
            // The next request can still resolve this URL from PostgreSQL.
            log.warn("Redis write failed for short code {}. The URL remains available in PostgreSQL.",
                    shortCode, exception);
        }
    }

    private String key(String shortCode) {
        return KEY_PREFIX + shortCode;
    }
}
