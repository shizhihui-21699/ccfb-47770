package com.ccfb.press.io;

import com.ccfb.press.model.Ad;
import com.ccfb.press.model.Article;
import com.ccfb.press.model.Block;
import com.ccfb.press.model.Edition;
import com.ccfb.press.model.LayoutConfig;
import com.ccfb.press.model.LayoutPlan;
import com.ccfb.press.model.PageLayout;
import com.ccfb.press.model.PlanMetrics;
import com.ccfb.press.model.Photo;
import com.ccfb.press.model.Placement;
import com.ccfb.press.press.Imposition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 版面需求/方案的 JSON 编解码,供 CLI 文件输入与 HTTP 服务报文使用。
 * 输入 JSON 示例见 {@code samples/sample-edition.json}。
 */
public final class EditionCodec {

    private EditionCodec() {
    }

    // ------------------------------------------------------------- 输入

    public static Edition fromJson(String json) {
        Object root = Json.parse(json);
        if (!(root instanceof Map<?, ?> rawRoot)) {
            throw new IllegalArgumentException("顶层必须是 JSON 对象");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> rootMap = (Map<String, Object>) rawRoot;

        String id = str(rootMap, "id", "edition");
        String date = str(rootMap, "date", "");
        int capacity = intVal(rootMap, "pageCapacity", 100);
        LayoutConfig config = parseConfig(rootMap.get("config"));

        List<Article> articles = new ArrayList<>();
        for (Map<String, Object> m : asMapList(rootMap.get("articles"))) {
            articles.add(new Article(
                    requiredId(m, "articles"),
                    str(m, "title", ""),
                    intVal(m, "area", 0),
                    bool(m, "continuable", false)));
        }
        List<Photo> photos = new ArrayList<>();
        for (Map<String, Object> m : asMapList(rootMap.get("photos"))) {
            photos.add(new Photo(
                    requiredId(m, "photos"),
                    str(m, "title", ""),
                    intVal(m, "area", 0),
                    bool(m, "color", false)));
        }
        List<Ad> ads = new ArrayList<>();
        for (Map<String, Object> m : asMapList(rootMap.get("ads"))) {
            ads.add(new Ad(
                    requiredId(m, "ads"),
                    str(m, "title", ""),
                    intVal(m, "area", 0),
                    bool(m, "color", false),
                    str(m, "brand", ""),
                    strOrNull(m, "competitorGroup"),
                    bool(m, "centerSpread", false)));
        }
        return new Edition(id, date, capacity, articles, photos, ads, config);
    }

    @SuppressWarnings("unchecked")
    private static LayoutConfig parseConfig(Object raw) {
        if (!(raw instanceof Map<?, ?> map)) {
            return new LayoutConfig();
        }
        long time = longVal((Map<String, Object>) map, "timeBudgetMs", 2_000L);
        int nodes = intVal((Map<String, Object>) map, "nodeBudget", 120_000);
        int maxPages = intVal((Map<String, Object>) map, "maxPages", 96);
        return new LayoutConfig(time, nodes, maxPages);
    }

    // ------------------------------------------------------------- 输出

    public static String writePlan(LayoutPlan plan) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("editionId", plan.getEditionId());
        root.put("date", plan.getDate());
        root.put("pageCount", plan.getPageCount());
        root.put("pageCapacity", plan.getPageCapacity());
        root.put("validated", true);

        PlanMetrics m = plan.getMetrics();
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("sheetCount", m.getSheetCount());
        metrics.put("colorPairs", m.getColorPairs());
        metrics.put("colorPages", m.getColorPages());
        metrics.put("wastedColorPages", m.getWastedColorPages());
        metrics.put("colorItemCount", m.getColorItemCount());
        metrics.put("colorItemArea", m.getColorItemArea());
        metrics.put("soldAdCount", m.getAdCount());
        metrics.put("soldAdArea", m.getSoldAdArea());
        metrics.put("centerAdCount", m.getCenterAdCount());
        metrics.put("jumpedArticleCount", m.getJumpedArticleCount());
        metrics.put("emptyPages", m.getEmptyPages());
        metrics.put("loadSquareSum", m.getLoadSquareSum());
        metrics.put("totalArea", m.getTotalArea());
        metrics.put("totalCapacity", m.getTotalCapacity());
        metrics.put("utilization", Math.round(m.utilization() * 1000.0) / 1000.0);
        metrics.put("adQualityScore", m.getAdQualityScore());
        metrics.put("elapsedMs", m.getElapsedMs());
        metrics.put("searchNodes", m.getSearchNodes());
        metrics.put("searchMode", m.getSearchMode());
        root.put("metrics", metrics);

        List<Object> imposition = new ArrayList<>();
        for (int[] pair : Imposition.pairPages(plan.getPageCount())) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("pairId", Imposition.pairId(pair[0]));
            pm.put("pages", List.of(pair[0], pair[1]));
            boolean colored = plan.page(pair[0]).isColor();
            pm.put("color", colored);
            imposition.add(pm);
        }
        root.put("imposition", imposition);

        List<Object> pages = new ArrayList<>();
        for (PageLayout p : plan.getPages()) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("page", p.getPageNumber());
            pm.put("pairId", p.getPairId());
            pm.put("matePage", p.getMatePage());
            pm.put("color", p.isColor());
            pm.put("usedArea", p.getUsedArea());
            pm.put("freeArea", p.freeArea(plan.getPageCapacity()));
            List<Object> blocks = new ArrayList<>();
            for (Block b : p.getBlocks()) {
                Map<String, Object> bm = new LinkedHashMap<>();
                bm.put("itemId", b.getItemId());
                bm.put("role", b.getRole().name());
                bm.put("area", b.getArea());
                blocks.add(bm);
            }
            pm.put("blocks", blocks);
            pages.add(pm);
        }
        root.put("pages", pages);

        List<Object> placements = new ArrayList<>();
        for (Placement p : plan.getPlacements()) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("itemId", p.getItemId());
            pm.put("type", p.getType().name());
            pm.put("pages", p.getPages());
            pm.put("areas", p.getAreas());
            placements.add(pm);
        }
        root.put("placements", placements);
        root.put("notes", plan.getNotes());
        return Json.pretty(root);
    }

    // ------------------------------------------------------------- helpers

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> asMapList(Object raw) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (raw instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> map) {
                    result.add((Map<String, Object>) map);
                }
            }
        }
        return result;
    }

    private static String requiredId(Map<String, Object> m, String section) {
        Object v = m.get("id");
        if (v == null || String.valueOf(v).isBlank()) {
            throw new IllegalArgumentException(section + " 中存在缺少 id 的条目: " + m);
        }
        return String.valueOf(v).trim();
    }

    private static String str(Map<String, Object> m, String key, String def) {
        Object v = m.get(key);
        return v == null ? def : String.valueOf(v);
    }

    private static String strOrNull(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v == null) {
            return null;
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }

    private static int intVal(Map<String, Object> m, String key, int def) {
        Object v = m.get(key);
        if (v instanceof Number n) {
            return n.intValue();
        }
        if (v instanceof String s && !s.isBlank()) {
            return Integer.parseInt(s.trim());
        }
        return def;
    }

    private static long longVal(Map<String, Object> m, String key, long def) {
        Object v = m.get(key);
        if (v instanceof Number n) {
            return n.longValue();
        }
        if (v instanceof String s && !s.isBlank()) {
            return Long.parseLong(s.trim());
        }
        return def;
    }

    private static boolean bool(Map<String, Object> m, String key, boolean def) {
        Object v = m.get(key);
        if (v instanceof Boolean b) {
            return b;
        }
        if (v instanceof String s) {
            return Boolean.parseBoolean(s.trim());
        }
        return def;
    }
}
