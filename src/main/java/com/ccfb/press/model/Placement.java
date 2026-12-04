package com.ccfb.press.model;

import java.util.List;

/**
 * 一个素材的完整落版决策。{@code pages} 与 {@code areas} 等长、一一对应,
 * {@code areas} 之和等于素材面积。
 *
 * <ul>
 *   <li>{@link Type#SINGLE_PAGE}:单版整块(pages 长度 1);</li>
 *   <li>{@link Type#ARTICLE_JUMP}:长稿转版,pages=[起版, 续版],续版号更大,只转一次;</li>
 *   <li>{@link Type#CENTER_SPREAD}:中心跨版,pages=[N/2, N/2+1]。</li>
 * </ul>
 */
public final class Placement {

    public enum Type { SINGLE_PAGE, ARTICLE_JUMP, CENTER_SPREAD }

    private final String itemId;
    private final Type type;
    private final List<Integer> pages;
    private final List<Integer> areas;

    public Placement(String itemId, Type type, List<Integer> pages, List<Integer> areas) {
        if (pages == null || areas == null || pages.isEmpty() || pages.size() != areas.size()) {
            throw new IllegalArgumentException("Placement  pages/areas 必须非空且等长: " + itemId);
        }
        this.itemId = itemId;
        this.type = type == null ? Type.SINGLE_PAGE : type;
        this.pages = List.copyOf(pages);
        this.areas = List.copyOf(areas);
    }

    public String getItemId() { return itemId; }
    public Type getType() { return type; }
    public List<Integer> getPages() { return pages; }
    public List<Integer> getAreas() { return areas; }

    public int totalArea() {
        int sum = 0;
        for (int a : areas) {
            sum += a;
        }
        return sum;
    }

    /** 该素材占用的全部版号(用于竞品相邻判定)。 */
    public List<Integer> pageSet() { return pages; }

    @Override
    public String toString() {
        return "Placement{" + itemId + "," + type + "," + pages + "," + areas + "}";
    }
}
