package com.metrodaily.layout.model;

import java.util.Objects;

/**
 * A sold advertisement.
 *
 * <p>Normal ads occupy {@code size} column-lines on one page. A centre-spread ad occupies
 * {@code size} on the left centre page and {@code rightSize} on the right centre page;
 * the two centre pages are mates on the same sheet.</p>
 *
 * @param competitorGroup ads sharing a non-null group may not sit on the same or adjacent pages
 * @param centerSpread    whether the ad is bound to the two middle pages
 * @param value           revenue weight used when space is short
 */
public record AdSpec(
        String id,
        int size,
        int rightSize,
        ColorRequirement color,
        String competitorGroup,
        boolean centerSpread,
        int value
) {
    public AdSpec {
        Objects.requireNonNull(id, "ad id");
        Objects.requireNonNull(color, "color requirement");
        if (id.isBlank()) {
            throw new IllegalArgumentException("ad id must not be blank");
        }
        if (size <= 0) {
            throw new IllegalArgumentException("ad " + id + " size must be positive");
        }
        if (centerSpread && rightSize <= 0) {
            throw new IllegalArgumentException("centre-spread ad " + id + " needs a positive rightSize");
        }
        if (!centerSpread) {
            rightSize = 0;
        }
        if (competitorGroup != null && competitorGroup.isBlank()) {
            competitorGroup = null;
        }
        if (value < 0) {
            throw new IllegalArgumentException("ad " + id + " value must not be negative");
        }
    }

    /** Convenience factory for a normal single-page ad. */
    public static AdSpec singlePage(String id, int size, ColorRequirement color,
                                    String competitorGroup, int value) {
        return new AdSpec(id, size, 0, color, competitorGroup, false, value);
    }

    /** Convenience factory for a centre-spread ad across the two middle pages. */
    public static AdSpec centerSpread(String id, int leftSize, int rightSize,
                                      ColorRequirement color, String competitorGroup, int value) {
        return new AdSpec(id, leftSize, rightSize, color, competitorGroup, true, value);
    }

    public int totalSize() {
        return centerSpread ? size + rightSize : size;
    }
}
