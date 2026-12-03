package com.example.urlshortener.service;

import com.example.urlshortener.exception.InvalidUrlException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UrlValidatorTest {

    private final UrlValidator validator = new UrlValidator();

    @Test
    void acceptsHttpAndHttpsUrls() {
        assertEquals("https://example.com/path?q=1", 
                validator.validateAndNormalize("https://example.com/path?q=1"));
        assertEquals("http://example.com", validator.validateAndNormalize("http://example.com"));
    }

    @Test
    void trimsSurroundingWhitespace() {
        assertEquals("https://example.com", validator.validateAndNormalize("  https://example.com  "));
    }

    @Test
    void rejectsJavascriptScheme() {
        assertThrows(InvalidUrlException.class,
                () -> validator.validateAndNormalize("javascript:alert(1)"));
    }

    @Test
    void rejectsUrlWithoutHost() {
        assertThrows(InvalidUrlException.class,
                () -> validator.validateAndNormalize("https:///path"));
    }

    @Test
    void rejectsMalformedUrl() {
        assertThrows(InvalidUrlException.class,
                () -> validator.validateAndNormalize("https://exa mple.com"));
    }
}
