package com.aryanmouli.evalharness;

import java.util.List;

/**
 * One row of a golden set: a prompt, the expected answer, and the keywords a
 * good answer must cover. Optional length bounds act as format checks
 * (0 means "no bound").
 */
public record GoldenCase(
        String id,
        String prompt,
        String expected,
        List<String> keywords,
        int minLength,
        int maxLength) {

    public GoldenCase {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id is required");
        if (prompt == null || prompt.isBlank()) throw new IllegalArgumentException("prompt is required for case " + id);
        if (expected == null) expected = "";
        keywords = keywords == null ? List.of() : List.copyOf(keywords);
        if (minLength < 0 || maxLength < 0) throw new IllegalArgumentException("length bounds must be >= 0 for case " + id);
        if (maxLength > 0 && minLength > maxLength)
            throw new IllegalArgumentException("minLength > maxLength for case " + id);
    }

    public GoldenCase(String id, String prompt, String expected, List<String> keywords) {
        this(id, prompt, expected, keywords, 0, 0);
    }
}
