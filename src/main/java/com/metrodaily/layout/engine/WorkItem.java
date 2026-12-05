package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.ColorRequirement;
import com.metrodaily.layout.model.ItemType;

/**
 * One unit of work in the editorial placement queue.
 * A jumpable article that is split enqueues a synthetic CONTINUATION carrying the remainder.
 */
public record WorkItem(
        ItemType type,
        String itemId,
        int size,
        ColorRequirement color,
        boolean jumpable,
        int sequence,
        boolean continuation,
        int headPage,
        String linkedArticleId
) {
    public boolean needsColor() {
        return color == ColorRequirement.COLOR_REQUIRED;
    }

    public static WorkItem article(String id, int size, ColorRequirement color,
                                   boolean jumpable, int sequence) {
        return new WorkItem(ItemType.ARTICLE, id, size, color, jumpable,
                sequence, false, -1, null);
    }

    public static WorkItem continuation(String id, int size, ColorRequirement color, int headPage) {
        return new WorkItem(ItemType.ARTICLE, id, size, color, false,
                Integer.MAX_VALUE, true, headPage, null);
    }

    public static WorkItem image(String id, int size, ColorRequirement color, String linkedArticleId) {
        return new WorkItem(ItemType.IMAGE, id, size, color, false,
                Integer.MAX_VALUE, false, -1, linkedArticleId);
    }

    public static WorkItem centerAd(String id, int size, ColorRequirement color) {
        return new WorkItem(ItemType.ADVERTISEMENT, id, size, color, false,
                Integer.MIN_VALUE, false, -1, null);
    }
}
