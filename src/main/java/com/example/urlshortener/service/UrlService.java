package com.example.urlshortener.service;

import com.example.urlshortener.exception.ShortCodeGenerationException;
import com.example.urlshortener.exception.ShortCodeNotFoundException;
import com.example.urlshortener.model.UrlCreationResult;
import com.example.urlshortener.model.UrlMapping;
import com.example.urlshortener.repository.UrlRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class UrlService {

    private static final Pattern SHORT_CODE_PATTERN = Pattern.compile("^[0-9a-zA-Z]{8}$");

    private final UrlRepository urlRepository;
    private final UrlCache urlCache;
    private final ShortCodeGenerator shortCodeGenerator;
    private final UrlValidator urlValidator;
    private final int maxCollisionAttempts;

    public UrlService(
            UrlRepository urlRepository,
            UrlCache urlCache,
            ShortCodeGenerator shortCodeGenerator,
            UrlValidator urlValidator,
            @Value("${app.short-code.max-collision-attempts:100}") int maxCollisionAttempts
    ) {
        this.urlRepository = urlRepository;
        this.urlCache = urlCache;
        this.shortCodeGenerator = shortCodeGenerator;
        this.urlValidator = urlValidator;
        this.maxCollisionAttempts = maxCollisionAttempts;
    }

    /**
     * One exact URL string maps to one short code. The transaction-scoped
     * PostgreSQL advisory lock prevents concurrent duplicate creation across nodes.
     */
    @Transactional
    public UrlCreationResult create(String rawUrl) {
        String originalUrl = urlValidator.validateAndNormalize(rawUrl);
        byte[] urlHash = shortCodeGenerator.hashUrl(originalUrl);

        urlRepository.acquireUrlCreationLock(shortCodeGenerator.advisoryLockKey(urlHash));

        Optional<UrlMapping> existing = urlRepository.findByUrlHashAndOriginalUrl(urlHash, originalUrl);
        if (existing.isPresent()) {
            return new UrlCreationResult(existing.get(), false);
        }

        for (int attempt = 0; attempt < maxCollisionAttempts; attempt++) {
            String candidate = shortCodeGenerator.generate(originalUrl, attempt);

            Optional<UrlMapping> inserted = urlRepository.insertIfShortCodeAvailable(
                    candidate,
                    urlHash,
                    originalUrl
            );

            if (inserted.isPresent()) {
                // Do not populate Redis before the database transaction commits.
                // The first redirect will populate the cache from the committed row.
                return new UrlCreationResult(inserted.get(), true);
            }

            // The candidate belongs to another URL. Try a deterministic next candidate.
        }

        throw new ShortCodeGenerationException(
                "Could not generate an available short code after " + maxCollisionAttempts + " attempts."
        );
    }

    @Transactional(readOnly = true)
    public String resolve(String shortCode) {
        if (shortCode == null || !SHORT_CODE_PATTERN.matcher(shortCode).matches()) {
            throw new ShortCodeNotFoundException(String.valueOf(shortCode));
        }

        Optional<String> cachedUrl = urlCache.get(shortCode);
        if (cachedUrl.isPresent()) {
            return cachedUrl.get();
        }

        UrlMapping mapping = urlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortCodeNotFoundException(shortCode));

        urlCache.put(shortCode, mapping.originalUrl());
        return mapping.originalUrl();
    }
}
