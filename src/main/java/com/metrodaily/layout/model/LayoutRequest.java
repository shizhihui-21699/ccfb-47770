package com.metrodaily.layout.model;

import java.util.List;
import java.util.Objects;

/**
 * One night's full input: everything the editor entered before press deadline.
 *
 * @param pageCapacity column-lines available on one page
 * @param deadlineNanos wall-clock search budget from {@link System#nanoTime()}
 */
public record LayoutRequest(
        List<Article> articles,
        List<ImageItem> images,
        List<AdSpec> ads,
        PressSpec press,
        int pageCapacity,
        long deadlineNanos
) {
    public LayoutRequest {
        articles = List.copyOf(articles);
        images = List.copyOf(images);
        ads = List.copyOf(ads);
        Objects.requireNonNull(press, "press");
        if (pageCapacity <= 0) {
            throw new IllegalArgumentException("pageCapacity must be positive");
        }
        if (deadlineNanos <= 0) {
            throw new IllegalArgumentException("deadlineNanos must be positive");
        }
    }

    public List<String> centerSpreadAdIds() {
        return ads.stream().filter(AdSpec::centerSpread).map(AdSpec::id).toList();
    }
}
