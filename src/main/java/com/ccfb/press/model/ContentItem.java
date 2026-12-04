package com.ccfb.press.model;

/**
 * 当晚录入的版面素材抽象基类:稿件 {@link Article}、图片 {@link Photo}、已售广告 {@link Ad}。
 *
 * <p>面积采用归一化"版面单位":一个版的可用容量为 {@link Edition#getPageCapacity()}
 * (默认 100,可理解为若干栏 × 行折算后的面积分)。面积只用于容量装箱,
 * 不做像素级二维排砖——夜班版面分配的难点全部在版级约束(拼版/套色/跨版/竞品/转版)上。
 */
public abstract class ContentItem {

    private final String id;
    private final String title;
    /** 占用面积(版面单位),必须为正。 */
    private final int area;
    /** 是否彩色内容(彩色图片/彩色广告):放置后会强制所在套色对变彩。 */
    private final boolean color;

    protected ContentItem(String id, String title, int area, boolean color) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("素材 id 不能为空");
        }
        if (area <= 0) {
            throw new IllegalArgumentException("素材[" + id + "]面积必须为正,实际=" + area);
        }
        this.id = id.trim();
        this.title = title == null ? "" : title;
        this.area = area;
        this.color = color;
    }

    /** ARTICLE / PHOTO / AD。 */
    public abstract String kind();

    public String getId() { return id; }
    public String getTitle() { return title; }
    public int getArea() { return area; }
    public boolean isColor() { return color; }

    @Override
    public String toString() {
        return kind() + "{" + id + ", area=" + area + (color ? ", 彩" : "") + "}";
    }
}
