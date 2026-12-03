package com.example.urlshortener.service;

import com.example.urlshortener.exception.InvalidUrlException;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

@Component
public class UrlValidator {

    private static final int MAX_URL_LENGTH = 2048;
    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");

    /**
     * Trims surrounding whitespace but otherwise preserves the submitted URL.
     * We intentionally do not canonicalize query parameters, paths, or host casing.
     */
    public String validateAndNormalize(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new InvalidUrlException("A URL is required.");
        }

        String url = rawUrl.trim();
        if (url.length() > MAX_URL_LENGTH) {
            throw new InvalidUrlException("URL must not exceed " + MAX_URL_LENGTH + " characters.");
        }

        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();

            if (!uri.isAbsolute() || scheme == null
                    || !ALLOWED_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT))) {
                throw new InvalidUrlException("Only absolute HTTP and HTTPS URLs are supported.");
            }

            if (uri.getHost() == null || uri.getHost().isBlank()) {
                throw new InvalidUrlException("URL must contain a valid host.");
            }

            if (uri.getUserInfo() != null) {
                throw new InvalidUrlException("URLs containing username/password information are not supported.");
            }

            return url;
        } catch (URISyntaxException exception) {
            throw new InvalidUrlException("URL is not syntactically valid.");
        }
    }
}
