package com.metrodaily.layout.json;

import com.metrodaily.layout.model.AdSpec;
import com.metrodaily.layout.model.Article;
import com.metrodaily.layout.model.ColorRequirement;
import com.metrodaily.layout.model.ImageItem;
import com.metrodaily.layout.model.LayoutPlan;
import com.metrodaily.layout.model.LayoutRequest;
import com.metrodaily.layout.model.Placement;
import com.metrodaily.layout.model.PressSpec;
import com.metrodaily.layout.model.Sheet;
import com.metrodaily.layout.model.SolveResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Maps between JSON maps and the immutable domain model. */
public final class LayoutJson {

    private LayoutJson() {
    }

    public static LayoutRequest toRequest(Map<String, Object> root) {
        int pageCapacity = intAt(root, "pageCapacity", 0);
        long deadlineMillis = longAt(root, "deadlineMillis", 3000L);
        PressSpec press = toPress(asMap(root.get("press"), "press"));

        List<Article> articles = new ArrayList<>();
        for (Object o : asList(root.get("articles"))) {
            Map<String, Object> m = asMap(o, "article");
            articles.add(new Article(
                    str(m, "id"),
                    intAt(m, "size", 0),
                    color(m),
                    boolAt(m, "jumpable", false),
                    intAt(m, "sequence", 0)));
        }
        List<ImageItem> images = new ArrayList<>();
        for (Object o : asList(root.get("images"))) {
            Map<String, Object> m = asMap(o, "image");
            String linked = m.get("articleId") == null ? null : String.valueOf(m.get("articleId"));
            images.add(new ImageItem(
                    str(m, "id"),
                    intAt(m, "size", 0),
                    color(m),
                    linked));
        }
        List<AdSpec> ads = new ArrayList<>();
        for (Object o : asList(root.get("ads"))) {
            Map<String, Object> m = asMap(o, "ad");
            String group = m.get("competitorGroup") == null ? null
                    : String.valueOf(m.get("competitorGroup"));
            ads.add(new AdSpec(
                    str(m, "id"),
                    intAt(m, "size", 0),
                    intAt(m, "rightSize", 0),
                    color(m),
                    group,
                    boolAt(m, "centerSpread", false),
                    intAt(m, "value", 0)));
        }
        return new LayoutRequest(articles, images, ads, press, pageCapacity,
                deadlineMillis * 1_000_000L);
    }

    public static Map<String, Object> fromResult(SolveResult result) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("status", result.status().name());
        root.put("elapsedMillis", result.elapsedNanos() / 1_000_000L);
        root.put("nodesVisited", result.nodesVisited());
        root.put("message", result.message());
        if (result.plan() != null) {
            root.put("plan", fromPlan(result.plan()));
        }
        return root;
    }

    public static Map<String, Object> fromPlan(LayoutPlan plan) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("pageCount", plan.pageCount());
        out.put("colorPairsEnabled", plan.colorPairsEnabled());
        out.put("colorPairsNeeded", plan.colorPairsNeeded());
        out.put("colorWastedPages", plan.colorWastedPages());
        out.put("adValuePlaced", plan.adValuePlaced());
        out.put("totalAdValue", plan.totalAdValue());
        out.put("jumpCount", plan.jumpCount());
        out.put("droppedAdIds", plan.droppedAdIds());

        List<Object> pages = new ArrayList<>();
        for (var page : plan.pages()) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("page", page.pageNumber());
            pm.put("used", page.used());
            pm.put("capacity", page.capacity());
            pm.put("color", page.color());
            List<Object> placements = new ArrayList<>();
            for (Placement p : page.placements()) {
                Map<String, Object> pl = new LinkedHashMap<>();
                pl.put("type", p.type().name());
                pl.put("itemId", p.itemId());
                pl.put("size", p.size());
                pl.put("partIndex", p.partIndex());
                pl.put("color", p.color());
                placements.add(pl);
            }
            pm.put("placements", placements);
            pages.add(pm);
        }
        out.put("pages", pages);

        List<Object> sheets = new ArrayList<>();
        for (Sheet sheet : plan.sheets()) {
            Map<String, Object> sm = new LinkedHashMap<>();
            sm.put("sheet", sheet.sheetIndex());
            sm.put("outerPages", sheet.outerPages());
            sm.put("innerPages", sheet.innerPages());
            sm.put("outerColor", sheet.outerColor());
            sm.put("innerColor", sheet.innerColor());
            sheets.add(sm);
        }
        out.put("sheets", sheets);
        return out;
    }

    // ------------------------------------------------------------------
    // small coercions
    // ------------------------------------------------------------------

    private static PressSpec toPress(Map<String, Object> m) {
        return new PressSpec(
                intAt(m, "minSheets", 1),
                intAt(m, "maxSheets", 16),
                intAt(m, "colorPairCapacity", 0));
    }

    private static ColorRequirement color(Map<String, Object> m) {
        Object v = m.get("color");
        if (v == null) {
            return ColorRequirement.BLACK_ONLY;
        }
        return ColorRequirement.valueOf(String.valueOf(v));
    }

    private static int intAt(Map<String, Object> m, String key, int dflt) {
        Object v = m.get(key);
        return v == null ? dflt : ((Number) v).intValue();
    }

    private static long longAt(Map<String, Object> m, String key, long dflt) {
        Object v = m.get(key);
        return v == null ? dflt : ((Number) v).longValue();
    }

    private static boolean boolAt(Map<String, Object> m, String key, boolean dflt) {
        Object v = m.get(key);
        return v == null ? dflt : (Boolean) v;
    }

    private static String str(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v == null) {
            throw new IllegalArgumentException("missing required string field: " + key);
        }
        return String.valueOf(v);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o, String what) {
        if (!(o instanceof Map)) {
            throw new IllegalArgumentException(what + " must be a JSON object");
        }
        return (Map<String, Object>) o;
    }

    private static List<Object> asList(Object o) {
        if (o == null) {
            return List.of();
        }
        if (!(o instanceof List)) {
            throw new IllegalArgumentException("expected a JSON array");
        }
        @SuppressWarnings("unchecked")
        List<Object> list = (List<Object>) o;
        return list;
    }
}
