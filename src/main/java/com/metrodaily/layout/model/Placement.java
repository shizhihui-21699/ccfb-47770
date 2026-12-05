package com.metrodaily.layout.model;

/**
 * One fragment of content placed on a page.
 *
 * <p>A jumped article produces two placements with the same item id: the head carries
 * {@code partIndex=0} and the continuation {@code partIndex=1}; every other item has part 0.</p>
 *
 * @param color whether the placement needs colour
 */
public record Placement(
        ItemType type,
        String itemId,
        int page,
        int size,
        int partIndex,
        boolean color
) {
    public Placement {
        if (page < 0) {
            throw new IllegalArgumentException("page must be >= 0");
        }
        if (size <= 0) {
            throw new IllegalArgumentException("placement size must be positive");
        }
        if (partIndex < 0 || partIndex > 1) {
            throw new IllegalArgumentException("partIndex must be 0 or 1 (at most one jump)");
        }
    }
}
