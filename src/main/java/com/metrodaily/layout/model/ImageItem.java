package com.metrodaily.layout.model;

import java.util.Objects;

/**
 * A standalone photo / graphic. When {@code articleId} is present the image must land on the
 * same page as, or a later page than, the first page of that article.
 */
public record ImageItem(
        String id,
        int size,
        ColorRequirement color,
        String articleId
) {
    public ImageItem {
        Objects.requireNonNull(id, "image id");
        Objects.requireNonNull(color, "color requirement");
        if (id.isBlank()) {
            throw new IllegalArgumentException("image id must not be blank");
        }
        if (size <= 0) {
            throw new IllegalArgumentException("image " + id + " size must be positive");
        }
        if (articleId != null && articleId.isBlank()) {
            articleId = null;
        }
    }
}
