package com.ccfb.press.engine;

import com.ccfb.press.model.Ad;
import com.ccfb.press.model.Article;
import com.ccfb.press.model.Block;
import com.ccfb.press.model.ContentItem;
import com.ccfb.press.model.Edition;
import com.ccfb.press.model.LayoutPlan;
import com.ccfb.press.model.PageLayout;
import com.ccfb.press.model.PlanMetrics;
import com.ccfb.press.model.Placement;
import com.ccfb.press.press.Imposition;
import com.ccfb.press.press.PageValues;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把搜索得到的素材落版决策 {@link Placement} 装配成不可变的 {@link LayoutPlan},
 * 计算逐版布局、套色传播结果与优化指标。装配是纯函数式的,便于测试与复验。
 */
public final class PlanAssembler {

    public LayoutPlan assemble(Edition edition, int pageCount, List<Placement> placements,
                              long elapsedMs, int searchNodes, String searchMode,
                              List<String> notes) {
        int cap = edition.getPageCapacity();
        Map<String, ContentItem> itemById = new HashMap<>();
        for (ContentItem item : edition.allItems()) {
            itemById.put(item.getId(), item);
        }

        // 1) 由决策展开为块,并按版归集
        Map<Integer, List<Block>> blocksByPage = new LinkedHashMap<>();
        int[] usedArea = new int[pageCount + 1];
        int[] colorContentCount = new int[pageCount + 1];

        for (Placement p : placements) {
            ContentItem item = itemById.get(p.getItemId());
            Block.Role role;
            switch (p.getType()) {
                case ARTICLE_JUMP:
                    role = Block.Role.ARTICLE_START;
                    break;
                case CENTER_SPREAD:
                    role = Block.Role.CENTER_LEFT;
                    break;
                default:
                    role = Block.Role.WHOLE;
            }
            for (int i = 0; i < p.getPages().size(); i++) {
                int page = p.getPages().get(i);
                int area = p.getAreas().get(i);
                Block.Role thisRole = role;
                if (p.getType() == Placement.Type.ARTICLE_JUMP && i == 1) {
                    thisRole = Block.Role.ARTICLE_CONTINUATION;
                } else if (p.getType() == Placement.Type.CENTER_SPREAD && i == 1) {
                    thisRole = Block.Role.CENTER_RIGHT;
                }
                Block block = new Block(p.getItemId(), page, area, thisRole);
                blocksByPage.computeIfAbsent(page, k -> new ArrayList<>()).add(block);
                usedArea[page] += area;
                if (item != null && item.isColor()) {
                    colorContentCount[page]++;
                }
            }
        }

        // 2) 套色传播:某版有彩色内容 -> 其对应版跟着变彩
        boolean[] colorContent = new boolean[pageCount + 1];
        boolean[] pageColor = new boolean[pageCount + 1];
        for (int p = 1; p <= pageCount; p++) {
            colorContent[p] = colorContentCount[p] > 0;
        }
        int colorPairs = 0;
        int colorPages = 0;
        int wastedColorPages = 0;
        for (int[] pair : Imposition.pairPages(pageCount)) {
            int a = pair[0];
            int b = pair[1];
            boolean pairActivated = colorContent[a] || colorContent[b];
            if (pairActivated) {
                colorPairs++;
            }
            for (int p : pair) {
                int mate = Imposition.mate(p);
                boolean colored = colorContent[p] || colorContent[mate];
                pageColor[p] = colored;
                if (colored) {
                    colorPages++;
                    if (!colorContent[p]) {
                        wastedColorPages++;
                    }
                }
            }
        }

        // 3) 逐版 PageLayout
        List<PageLayout> pages = new ArrayList<>(pageCount);
        for (int p = 1; p <= pageCount; p++) {
            List<Block> blocks = blocksByPage.getOrDefault(p, List.of());
            pages.add(new PageLayout(p, Imposition.pairId(p), Imposition.mate(p),
                    pageColor[p], blocks, usedArea[p]));
        }

        // 4) 指标
        int colorItemCount = 0;
        int colorItemArea = 0;
        int soldAdArea = 0;
        int centerAdCount = 0;
        int jumpedCount = 0;
        long adQuality = 0L;
        for (ContentItem item : edition.allItems()) {
            if (item.isColor()) {
                colorItemCount++;
                colorItemArea += item.getArea();
            }
            if (item instanceof Ad ad) {
                soldAdArea += item.getArea();
                if (ad.isCenterSpread()) {
                    centerAdCount++;
                }
                Placement pl = placements.stream()
                        .filter(x -> x.getItemId().equals(item.getId()))
                        .findFirst().orElse(null);
                if (pl != null) {
                    for (int i = 0; i < pl.getPages().size(); i++) {
                        adQuality += (long) pl.getAreas().get(i)
                                * PageValues.weight(pl.getPages().get(i), pageCount);
                    }
                }
            }
            if (item instanceof Article && placements.stream()
                    .anyMatch(x -> x.getItemId().equals(item.getId())
                            && x.getType() == Placement.Type.ARTICLE_JUMP)) {
                jumpedCount++;
            }
        }

        PlanMetrics metrics = new PlanMetrics(
                pageCount, Imposition.sheetCount(pageCount),
                colorPairs, colorPages, wastedColorPages,
                colorItemCount, colorItemArea,
                edition.getAds().size(), soldAdArea, centerAdCount, jumpedCount,
                emptyPages(usedArea, pageCount), loadSquareSum(usedArea, pageCount),
                edition.totalArea(), pageCount * cap,
                adQuality, elapsedMs, searchNodes, searchMode);

        return new LayoutPlan(edition, pageCount, pages, placements, metrics, notes);
    }

    private static int emptyPages(int[] usedArea, int pageCount) {
        int empty = 0;
        for (int p = 1; p <= pageCount; p++) {
            if (usedArea[p] == 0) {
                empty++;
            }
        }
        return empty;
    }

    private static long loadSquareSum(int[] usedArea, int pageCount) {
        long sum = 0;
        for (int p = 1; p <= pageCount; p++) {
            sum += (long) usedArea[p] * usedArea[p];
        }
        return sum;
    }
}
