package com.example.urlshortener.model;

public record UrlCreationResult(
        UrlMapping mapping,
        boolean created
) {
}
