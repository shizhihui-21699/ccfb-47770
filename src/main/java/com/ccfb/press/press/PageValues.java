package com.ccfb.press.press;

/**
 * 版位商业价值权重:用于"已售广告版位最优"的次级目标。
 *
 * <p>权重只影响同版数、同彩版指标下的方案取舍(广告优先落头版/末版/中心跨版及中缝附近),
 * 不影响任何硬约束。数值是归一化的相对分(约 10..83),可按报社实际广告价目表调整。
 */
public final class PageValues {

    private PageValues() {
    }

    public static int weight(int page, int pageCount) {
        int w = 10; // 普通内版基线
        if (page == 1) {
            w += 40; // 头版(封面)
        }
        if (page == pageCount) {
            w += 30; // 末版/封底
        }
        int cl = Imposition.centerLeft(pageCount);
        int cr = Imposition.centerRight(pageCount);
        if (page == cl || page == cr) {
            w += 25; // 中心跨版位
        }
        int distanceToCenter = Math.min(Math.abs(page - cl), Math.abs(page - cr));
        w += Math.max(0, 8 - distanceToCenter); // 越靠近中缝越值钱
        return w;
    }
}
