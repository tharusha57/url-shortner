package com.example.urlshortener.service;

import com.example.urlshortener.exception.ShortCodeNotFoundException;
import com.example.urlshortener.model.UrlMapping;
import com.example.urlshortener.repository.UrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UrlServiceTest {

    @Mock
    private UrlRepository repository;

    @Mock
    private UrlCache cache;

    private ShortCodeGenerator generator;
    private UrlService service;

    @BeforeEach
    void setUp() {
        generator = new ShortCodeGenerator(8);
        service = new UrlService(repository, cache, generator, new UrlValidator(), 10);
    }

    @Test
    void createsNewMappingWhenUrlDoesNotExist() {
        String url = "https://example.com/new";
        String code = generator.generate(url, 0);
        UrlMapping mapping = new UrlMapping(code, url, Instant.now());

        when(repository.findByUrlHashAndOriginalUrl(any(byte[].class), eq(url)))
                .thenReturn(Optional.empty());
        when(repository.insertIfShortCodeAvailable(eq(code), any(byte[].class), eq(url)))
                .thenReturn(Optional.of(mapping));

        var result = service.create(url);

        assertTrue(result.created());
        assertEquals(code, result.mapping().shortCode());
        verify(repository).acquireUrlCreationLock(anyLong());
    }

    @Test
    void returnsExistingMappingForDuplicateUrl() {
        String url = "https://example.com/existing";
        UrlMapping existing = new UrlMapping("aB12xYz9", url, Instant.now());

        when(repository.findByUrlHashAndOriginalUrl(any(byte[].class), eq(url)))
                .thenReturn(Optional.of(existing));

        var result = service.create(url);

        assertFalse(result.created());
        assertEquals(existing.shortCode(), result.mapping().shortCode());
        verify(repository, never()).insertIfShortCodeAvailable(anyString(), any(byte[].class), anyString());
    }

    @Test
    void retriesWhenGeneratedShortCodeCollides() {
        String url = "https://example.com/collision";
        String firstCandidate = generator.generate(url, 0);
        String secondCandidate = generator.generate(url, 1);
        UrlMapping inserted = new UrlMapping(secondCandidate, url, Instant.now());

        when(repository.findByUrlHashAndOriginalUrl(any(byte[].class), eq(url)))
                .thenReturn(Optional.empty());
        when(repository.insertIfShortCodeAvailable(eq(firstCandidate), any(byte[].class), eq(url)))
                .thenReturn(Optional.empty());
        when(repository.insertIfShortCodeAvailable(eq(secondCandidate), any(byte[].class), eq(url)))
                .thenReturn(Optional.of(inserted));

        var result = service.create(url);

        assertTrue(result.created());
        assertEquals(secondCandidate, result.mapping().shortCode());
        verify(repository, times(2))
                .insertIfShortCodeAvailable(anyString(), any(byte[].class), eq(url));
    }

    @Test
    void resolvesFromCacheWithoutQueryingDatabase() {
        String code = "aB12xYz9";
        String url = "https://example.com/cached";
        when(cache.get(code)).thenReturn(Optional.of(url));

        assertEquals(url, service.resolve(code));
        verify(repository, never()).findByShortCode(anyString());
    }

    @Test
    void loadsFromDatabaseAndPopulatesCacheOnMiss() {
        String code = "aB12xYz9";
        String url = "https://example.com/database";
        when(cache.get(code)).thenReturn(Optional.empty());
        when(repository.findByShortCode(code))
                .thenReturn(Optional.of(new UrlMapping(code, url, Instant.now())));

        assertEquals(url, service.resolve(code));
        verify(cache).put(code, url);
    }

    @Test
    void throwsNotFoundWhenCodeDoesNotExist() {
        String code = "aB12xYz9";
        when(cache.get(code)).thenReturn(Optional.empty());
        when(repository.findByShortCode(code)).thenReturn(Optional.empty());

        assertThrows(ShortCodeNotFoundException.class, () -> service.resolve(code));
    }
}
