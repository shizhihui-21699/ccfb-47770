package com.ccfb.press.model;

/**
 * 已售广告(合同必须落版,一条都不能丢)。
 *
 * <ul>
 *   <li>{@code brand}:广告主品牌名,用于报告展示;</li>
 *   <li>{@code competitorGroup}:竞品组标识,同组内任意两条广告互为竞品,
 *       不得放在同版或相邻版(例如 "cola" 下的可口可乐与百事可乐);</li>
 *   <li>{@code centerSpread}:是否中心跨版广告——只能落在全报最中间两版
 *       (N/2 与 N/2+1),面积按跨版整幅计(最大 2×单版容量)。</li>
 * </ul>
 */
public final class Ad extends ContentItem {

    private final String brand;
    private final String competitorGroup;
    private final boolean centerSpread;

    public Ad(String id, String title, int area, boolean color,
              String brand, String competitorGroup, boolean centerSpread) {
        super(id, title, area, color);
        this.brand = brand == null ? "" : brand;
        this.competitorGroup = (competitorGroup == null || competitorGroup.isBlank())
                ? null : competitorGroup.trim();
        this.centerSpread = centerSpread;
    }

    @Override
    public String kind() { return "AD"; }

    public String getBrand() { return brand; }

    /** 同属一个非空竞品组即为竞品。 */
    public boolean isCompetitorOf(Ad other) {
        return competitorGroup != null
                && other != null
                && competitorGroup.equals(other.competitorGroup);
    }

    public String getCompetitorGroup() { return competitorGroup; }

    public boolean isCenterSpread() { return centerSpread; }
}
