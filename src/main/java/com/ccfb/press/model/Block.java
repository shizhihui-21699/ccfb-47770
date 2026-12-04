package com.ccfb.press.model;

/**
 * 一个素材在某一个版上的一个落版块(面积单元)。
 * 一个素材可能对应多个块:转版长稿=起版块+续版块;中心跨版广告=中左块+中右块。
 */
public final class Block {

    public enum Role {
        /** 整块落在一个版上的普通素材。 */
        WHOLE,
        /** 转版长稿的起版块。 */
        ARTICLE_START,
        /** 转版长稿的续版块(在更靠后的版)。 */
        ARTICLE_CONTINUATION,
        /** 中心跨版广告在最中间左版的块。 */
        CENTER_LEFT,
        /** 中心跨版广告在最中间右版的块。 */
        CENTER_RIGHT
    }

    private final String itemId;
    /** 版号,1-based 阅读顺序。 */
    private final int page;
    /** 该块在本版占用的面积单位。 */
    private final int area;
    private final Role role;

    public Block(String itemId, int page, int area, Role role) {
        if (itemId == null || itemId.isBlank()) {
            throw new IllegalArgumentException("Block.itemId 不能为空");
        }
        if (page < 1 || area <= 0) {
            throw new IllegalArgumentException("Block 非法: page=" + page + ", area=" + area);
        }
        this.itemId = itemId;
        this.page = page;
        this.area = area;
        this.role = role == null ? Role.WHOLE : role;
    }

    public String getItemId() { return itemId; }
    public int getPage() { return page; }
    public int getArea() { return area; }
    public Role getRole() { return role; }

    @Override
    public String toString() {
        return "Block{" + itemId + "@P" + page + "(" + area + ")," + role + "}";
    }
}
