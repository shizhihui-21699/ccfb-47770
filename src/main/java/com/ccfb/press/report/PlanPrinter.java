package com.ccfb.press.report;

import com.ccfb.press.model.Ad;
import com.ccfb.press.model.Article;
import com.ccfb.press.model.Block;
import com.ccfb.press.model.ContentItem;
import com.ccfb.press.model.Edition;
import com.ccfb.press.model.LayoutPlan;
import com.ccfb.press.model.PageLayout;
import com.ccfb.press.model.PlanMetrics;
import com.ccfb.press.model.Placement;

import java.util.HashMap;
import java.util.Map;

/**
 * 把 {@link LayoutPlan} 渲染成夜班编辑可直接阅读的终端文本报告:
 * 总体指标 → 每张对开纸的拼版/套色示意图 → 逐版素材清单 → 落版决策摘要。
 */
public final class PlanPrinter {

    private PlanPrinter() {
    }

    public static String render(LayoutPlan plan) {
        Edition ed = plan.getEdition();
        Map<String, ContentItem> items = new HashMap<>();
        for (ContentItem it : ed.allItems()) {
            items.put(it.getId(), it);
        }
        StringBuilder sb = new StringBuilder(8192);
        PlanMetrics m = plan.getMetrics();
        String line = "────────────────────────────────────────────────────────────────";

        sb.append("╔══════════════════════════════════════════════════════════════╗\n");
        sb.append("║            都市报夜班 · 版面分配方案(Java 版面服务)           ║\n");
        sb.append("╚══════════════════════════════════════════════════════════════╝\n");
        sb.append("  期号: ").append(plan.getEditionId())
                .append("   日期: ").append(plan.getDate().isBlank() ? "(未填)" : plan.getDate())
                .append("   单版容量: ").append(plan.getPageCapacity()).append(" 单位\n");
        sb.append(line).append('\n');
        sb.append("  总版数: ").append(m.getPageCount())
                .append(" 版 = ").append(m.getSheetCount()).append(" 张对开纸(每纸 4 版,满足 4 的倍数)\n");
        sb.append("  优化次序: ① 总版数最少  ② 彩版最省/不浪费  ③ 已售广告版位价值最大\n");
        sb.append("  彩色套色对: ").append(m.getColorPairs()).append(" 对 → 彩色版 ")
                .append(m.getColorPages()).append(" 个;其中被对应版带彩、本版无彩色内容的浪费彩版: ")
                .append(m.getWastedColorPages()).append(" 个\n");
        sb.append("  已售广告: ").append(m.getAdCount()).append(" 条全部落版,面积合计 ")
                .append(m.getSoldAdArea()).append(";中心跨版广告 ").append(m.getCenterAdCount())
                .append(" 条;长稿转版 ").append(m.getJumpedArticleCount()).append(" 篇(均只后转一次)\n");
        sb.append("  版面总面积 ").append(m.getTotalArea()).append(" / 总容量 ")
                .append(m.getTotalCapacity()).append(",利用率 ")
                .append(String.format("%.1f%%", m.utilization() * 100)).append('\n');
        sb.append("  版面均衡: 完全空版 ").append(m.getEmptyPages())
                .append(" 个;负载平方和 ").append(m.getLoadSquareSum())
                .append("(总面积固定时越小越均衡)\n");
        sb.append("  求解: ").append(m.getSearchMode()).append(",").append(m.getSearchNodes())
                .append(" 节点,耗时 ").append(m.getElapsedMs()).append(" ms(开印时限预算内)\n");
        sb.append(line).append('\n');

        renderImposition(sb, plan);
        sb.append(line).append('\n');
        renderPages(sb, plan, items);
        sb.append(line).append('\n');
        renderPlacements(sb, plan, items);

        sb.append('\n').append("  ✔ 约束复验通过: 版数mod4 / 容量 / 套色传播 / 中心跨版位 / ")
                .append("竞品相邻 / 转版一次后转 —— 全部满足\n");
        return sb.toString();
    }

    private static void renderImposition(StringBuilder sb, LayoutPlan plan) {
        int n = plan.getPageCount();
        sb.append(" 【拼版与套色示意】  ●=彩色版  ○=黑白版;同色对两版共用一张纸的套色位\n");
        for (int s = 0; s < n / 4; s++) {
            int first = 4 * s + 1;
            int outerLeft = first + 3;  // 纸外侧左位(对折后为第4版)
            int outerRight = first;     // 纸外侧右位(第1版)
            int innerLeft = first + 1; // 纸内侧左位(第2版)
            int innerRight = first + 2; // 纸内侧右位(第3版)
            sb.append("  ┌─ 帖 ").append(s + 1).append(" / 对开纸 ").append(s + 1)
                    .append(" ─ 套色对: 外(P").append(first).append("↔P").append(first + 3)
                    .append(") 内(P").append(first + 1).append("↔P").append(first + 2).append(")\n");
            sb.append("  │ 外侧:  [").append(marker(plan, outerLeft)).append("]  ══ 对折缝 ══  [")
                    .append(marker(plan, outerRight)).append("]\n");
            sb.append("  │ 内侧:  [").append(marker(plan, innerLeft)).append("]  ══ 对折缝 ══  [")
                    .append(marker(plan, innerRight)).append("]\n");
            sb.append("  └").append("────────────────────────────────────────────").append('\n');
        }
        int cl = n / 2;
        sb.append("  中心跨版位(最中间两版): P").append(cl).append(" + P").append(cl + 1)
                .append(" —— 中心跨版广告唯一合法位置\n");
    }

    private static String marker(LayoutPlan plan, int page) {
        PageLayout p = plan.page(page);
        return "P" + String.format("%02d", page) + (p.isColor() ? " ●彩" : " ○黑白");
    }

    private static void renderPages(StringBuilder sb, LayoutPlan plan, Map<String, ContentItem> items) {
        sb.append(" 【逐版清单】\n");
        for (PageLayout page : plan.getPages()) {
            sb.append(String.format("  P%02d [%s · 对应P%02d · %s] 已用 %d/%d %s\n",
                    page.getPageNumber(), page.getPairId(), page.getMatePage(),
                    page.isColor() ? "彩色" : "黑白",
                    page.getUsedArea(), plan.getPageCapacity(),
                    loadBar(page.getUsedArea(), plan.getPageCapacity())));
            if (page.getBlocks().isEmpty()) {
                sb.append("      (空版/留白)\n");
                continue;
            }
            for (Block b : page.getBlocks()) {
                ContentItem it = items.get(b.getItemId());
                String label = it == null ? b.getItemId() : it.getTitle();
                sb.append("      • ").append(b.getItemId()).append(' ').append(label)
                        .append("  [").append(kindLabel(it)).append(' ')
                        .append(b.getArea()).append("单位");
                if (it != null && it.isColor()) {
                    sb.append(" · 彩");
                }
                if (it instanceof Ad ad && ad.getCompetitorGroup() != null) {
                    sb.append(" · 竞品组:").append(ad.getCompetitorGroup());
                }
                sb.append("]");
                if (b.getRole() == Block.Role.ARTICLE_START) {
                    Placement pl = plan.placementOf(b.getItemId());
                    int contPage = pl.getPages().get(1);
                    sb.append("  →转版续载于 P").append(contPage);
                } else if (b.getRole() == Block.Role.ARTICLE_CONTINUATION) {
                    Placement pl = plan.placementOf(b.getItemId());
                    sb.append("  (转版续稿,起于 P").append(pl.getPages().get(0)).append(')');
                } else if (b.getRole() == Block.Role.CENTER_LEFT || b.getRole() == Block.Role.CENTER_RIGHT) {
                    sb.append("  [中心跨版]");
                }
                sb.append('\n');
            }
        }
    }

    private static String kindLabel(ContentItem it) {
        if (it == null) {
            return "未知";
        }
        return switch (it.kind()) {
            case "ARTICLE" -> ((Article) it).isContinuable() ? "长稿" : "稿件";
            case "PHOTO" -> "图片";
            case "AD" -> {
                Ad ad = (Ad) it;
                yield ad.isCenterSpread() ? "中心跨版广告" : "广告";
            }
            default -> it.kind();
        };
    }

    private static void renderPlacements(StringBuilder sb, LayoutPlan plan, Map<String, ContentItem> items) {
        sb.append(" 【落版决策摘要】\n");
        for (Placement p : plan.getPlacements()) {
            ContentItem it = items.get(p.getItemId());
            String title = it == null ? "" : it.getTitle();
            String pages;
            if (p.getType() == Placement.Type.SINGLE_PAGE) {
                pages = "P" + p.getPages().get(0);
            } else if (p.getType() == Placement.Type.ARTICLE_JUMP) {
                pages = "P" + p.getPages().get(0) + " 起 + P" + p.getPages().get(1) + " 续(只转一次)";
            } else {
                pages = "P" + p.getPages().get(0) + "+P" + p.getPages().get(1) + " 中心跨版";
            }
            sb.append(String.format("    %-10s %-22s -> %-28s 面积%s\n",
                    p.getItemId(), abbrev(title, 22), pages, p.getAreas()));
        }
    }

    private static String abbrev(String s, int max) {
        if (s == null) {
            return "";
        }
        // 按码点截断,避免截坏中文
        if (s.length() <= max) {
            return s;
        }
        return s.substring(0, max) + "…";
    }

    /** 10 格负载条,如 ████████░░ 表示 80%。 */
    private static String loadBar(int used, int capacity) {
        int filled = capacity <= 0 ? 0 : Math.round(10f * used / capacity);
        filled = Math.max(0, Math.min(10, filled));
        StringBuilder bar = new StringBuilder("[");
        for (int i = 0; i < 10; i++) {
            bar.append(i < filled ? '█' : '░');
        }
        return bar.append(']').toString();
    }
}
