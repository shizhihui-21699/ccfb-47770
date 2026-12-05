package com.metrodaily.layout.model;

import java.util.Objects;

/**
 * A news article. Size is measured in column-lines (the single internal capacity unit).
 *
 * @param sequence lower values must start on an earlier page; equal values may share order
 * @param jumpable whether the article may continue exactly once onto a later page
 */
public record Article(
        String id,
        int size,
        ColorRequirement color,
        boolean jumpable,
        int sequence
) {
    public Article {
        Objects.requireNonNull(id, "article id");
        Objects.requireNonNull(color, "color requirement");
        if (id.isBlank()) {
            throw new IllegalArgumentException("article id must not be blank");
        }
        if (size <= 0) {
            throw new IllegalArgumentException("article " + id + " size must be positive");
        }
    }
}
