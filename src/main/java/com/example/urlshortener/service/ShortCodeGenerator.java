package com.example.urlshortener.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

@Component
public class ShortCodeGenerator {

    private static final String BASE62_ALPHABET =
            "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final BigInteger BASE = BigInteger.valueOf(62);

    // A SHA-256 digest is 256 bits. 43 Base62 digits are sufficient to represent it.
    private static final int SHA256_BASE62_WIDTH = 43;

    private final int codeLength;

    public ShortCodeGenerator(@Value("${app.short-code.length:8}") int codeLength) {
        if (codeLength < 1 || codeLength > SHA256_BASE62_WIDTH) {
            throw new IllegalArgumentException("Short-code length must be between 1 and 43.");
        }
        this.codeLength = codeLength;
    }

    /** Stable identity hash for the exact URL string. */
    public byte[] hashUrl(String originalUrl) {
        return sha256(originalUrl.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Produces a deterministic candidate. Attempt zero hashes the URL itself;
     * subsequent attempts add a deterministic counter to resolve short-code collisions.
     */
    public String generate(String originalUrl, int collisionAttempt) {
        if (collisionAttempt < 0) {
            throw new IllegalArgumentException("collisionAttempt cannot be negative.");
        }

        String input = collisionAttempt == 0
                ? originalUrl
                : originalUrl + "\u0000" + collisionAttempt;

        byte[] digest = sha256(input.getBytes(StandardCharsets.UTF_8));
        BigInteger number = new BigInteger(1, digest);
        String encoded = encodeBase62(number);

        String fixedWidth = "0".repeat(Math.max(0, SHA256_BASE62_WIDTH - encoded.length())) + encoded;
        return fixedWidth.substring(0, codeLength);
    }

    /**
     * PostgreSQL advisory-lock key. A 64-bit prefix collision only causes extra
     * serialization; exact URL comparison still determines duplicate identity.
     */
    public long advisoryLockKey(byte[] urlHash) {
        if (urlHash.length < Long.BYTES) {
            throw new IllegalArgumentException("URL hash must contain at least 8 bytes.");
        }
        return ByteBuffer.wrap(urlHash, 0, Long.BYTES).getLong();
    }

    private String encodeBase62(BigInteger value) {
        if (value.equals(BigInteger.ZERO)) {
            return "0";
        }

        StringBuilder reversed = new StringBuilder();
        BigInteger current = value;

        while (current.signum() > 0) {
            BigInteger[] division = current.divideAndRemainder(BASE);
            reversed.append(BASE62_ALPHABET.charAt(division[1].intValue()));
            current = division[0];
        }

        return reversed.reverse().toString();
    }

    private byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException exception) {
            // SHA-256 is required by every Java implementation.
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }
}
