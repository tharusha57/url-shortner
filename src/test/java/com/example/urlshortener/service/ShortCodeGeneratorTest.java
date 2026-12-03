package com.example.urlshortener.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShortCodeGeneratorTest {

    private final ShortCodeGenerator generator = new ShortCodeGenerator(8);

    @Test
    void generatesEightBase62Characters() {
        String code = generator.generate("https://example.com/a-long-path", 0);

        assertEquals(8, code.length());
        assertTrue(code.matches("[0-9a-zA-Z]{8}"));
    }

    @Test
    void generationIsDeterministicForSameUrlAndAttempt() {
        String first = generator.generate("https://example.com", 0);
        String second = generator.generate("https://example.com", 0);

        assertEquals(first, second);
    }

    @Test
    void differentCollisionAttemptsProduceDifferentCandidates() {
        String first = generator.generate("https://example.com", 0);
        String second = generator.generate("https://example.com", 1);

        assertNotEquals(first, second);
    }

    @Test
    void urlHashIsSha256Length() {
        assertEquals(32, generator.hashUrl("https://example.com").length);
    }
}
