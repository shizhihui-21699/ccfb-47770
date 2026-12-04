package com.ccfb.press.engine;

import com.ccfb.press.model.Ad;
import com.ccfb.press.model.Article;
import com.ccfb.press.model.Block;
import com.ccfb.press.model.ContentItem;
import com.ccfb.press.model.Edition;
import com.ccfb.press.model.LayoutPlan;
import com.ccfb.press.model.PageLayout;
import com.ccfb.press.model.Placement;
import com.ccfb.press.press.Imposition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 方案复验器:独立于搜索过程,逐条核对题目中的全部硬约束。
 *
 * <p>搜索生成的每个候选都已按约束过滤,但最终方案仍统一过一遍本校验器——
 * 它既是服务的最后一道防线,也是自测中"注入坏方案能被抓到"的依据。
 */
public final class ConstraintValidator {

    public List<Violation> validate(Edition edition, LayoutPlan plan) {
        List<Violation> v = new ArrayList<>();
        if (edition == null || plan == null) {
            v.add(new Violation("NULL_PLAN", "输入或方案为空"));
            return v;
        }
        int n = plan.getPageCount();
        int cap = edition.getPageCapacity();

        // 1) 总版数必须是 4 的倍数
        if (!Imposition.isMultipleOfFour(n) || plan.getPages().size() != n) {
            v.add(new Violation("PAGE_COUNT_MOD4", "总版数必须是 4 的倍数且页数齐全: n=" + n
                    + ", pages=" + plan.getPages().size()));
        }

        Map<String, ContentItem> itemById = new HashMap<>();
        for (ContentItem item : edition.allItems()) {
            itemById.put(item.getId(), item);
        }
        Map<String, Placement> placementById = new HashMap<>();
        for (Placement p : plan.getPlacements()) {
            if (placementById.put(p.getItemId(), p) != null) {
                v.add(new Violation("DUPLICATE_PLACEMENT", "素材出现多条落版决策: " + p.getItemId()));
            }
        }

        // 2) 每个素材恰好落版一次,面积守恒,版号合法
        for (ContentItem item : edition.allItems()) {
            Placement p = placementById.get(item.getId());
            if (p == null) {
                v.add(new Violation("ITEM_NOT_PLACED", "素材未排入任何版: " + item.getId()));
                continue;
            }
            if (p.totalArea() != item.getArea()) {
                v.add(new Violation("AREA_MISMATCH",
                        "素材[" + item.getId() + "]落版面积 " + p.totalArea() + " != 录入面积 " + item.getArea()));
            }
            for (int page : p.getPages()) {
                if (page < 1 || page > n) {
                    v.add(new Violation("PAGE_OUT_OF_RANGE",
                            "素材[" + item.getId() + "]落到非法版号 P" + page + "(总版数 " + n + ")", page));
                }
            }
            checkItemSpecificRules(edition, item, p, n, v);
        }
        for (String pid : placementById.keySet()) {
            if (!itemById.containsKey(pid)) {
                v.add(new Violation("UNKNOWN_ITEM", "方案包含输入中不存在的素材: " + pid));
            }
        }

        // 3) 逐版容量与 PageLayout 账目
        int[] used = new int[n + 1];
        boolean[] colorContent = new boolean[n + 1];
        for (PageLayout page : plan.getPages()) {
            int p = page.getPageNumber();
            int sum = 0;
            for (Block b : page.getBlocks()) {
                ContentItem item = itemById.get(b.getItemId());
                if (item == null) {
                    v.add(new Violation("UNKNOWN_BLOCK_ITEM", "P" + p + " 上的块引用了未知素材 " + b.getItemId(), p));
                    continue;
                }
                if (b.getPage() != p) {
                    v.add(new Violation("BLOCK_PAGE_MISMATCH",
                            "块[" + b.getItemId() + "]登记在 P" + p + " 但块内版号为 P" + b.getPage(), p));
                }
                sum += b.getArea();
                used[p] += b.getArea();
                if (item.isColor()) {
                    colorContent[p] = true;
                }
            }
            if (sum > cap) {
                v.add(new Violation("CAPACITY_EXCEEDED",
                        "P" + p + " 占用 " + sum + " 超过单版容量 " + cap, p));
            }
            if (page.getUsedArea() != sum) {
                v.add(new Violation("PAGE_USED_MISMATCH",
                        "P" + p + " 记录已用 " + page.getUsedArea() + " 与块合计 " + sum + " 不一致", p));
            }
            if (!Imposition.pairId(p).equals(page.getPairId())
                    || Imposition.mate(p) != page.getMatePage()) {
                v.add(new Violation("IMPOSITION_MISMATCH",
                        "P" + p + " 的拼版对/对应版登记错误: 登记 " + page.getPairId()
                                + "↔P" + page.getMatePage(), p));
            }
        }

        // 4) 套色传播:有彩色内容的版与其对应版都必须标彩,且不得多标
        for (int p = 1; p <= n; p++) {
            boolean expectedColor = colorContent[p] || colorContent[Imposition.mate(p)];
            boolean actualColor = plan.page(p).isColor();
            if (expectedColor != actualColor) {
                v.add(new Violation("COLOR_PROPAGATION",
                        "P" + p + " 彩色状态错误: 期望 color=" + expectedColor
                                + "(本版彩色内容=" + colorContent[p]
                                + ",对应版 P" + Imposition.mate(p) + "),实际=" + actualColor, p));
            }
        }

        // 5) 竞品广告不得同版或相邻版
        List<Ad> ads = edition.getAds();
        for (int i = 0; i < ads.size(); i++) {
            Ad a = ads.get(i);
            Placement pa = placementById.get(a.getId());
            if (pa == null) {
                continue;
            }
            for (int j = i + 1; j < ads.size(); j++) {
                Ad b = ads.get(j);
                if (!a.isCompetitorOf(b)) {
                    continue;
                }
                Placement pb = placementById.get(b.getId());
                if (pb == null) {
                    continue;
                }
                int minDistance = Integer.MAX_VALUE;
                int[] hit = null;
                for (int x : pa.getPages()) {
                    for (int y : pb.getPages()) {
                        int d = Math.abs(x - y);
                        if (d < minDistance) {
                            minDistance = d;
                            hit = new int[]{x, y};
                        }
                    }
                }
                if (minDistance <= 1) {
                    v.add(new Violation("COMPETITOR_ADJACENT",
                            "竞品广告[" + a.getId() + "(" + a.getBrand() + ")] 与 ["
                                    + b.getId() + "(" + b.getBrand() + ")] 落在同版或相邻版"
                                    + "(P" + hit[0] + " / P" + hit[1] + ",距离=" + minDistance + ")",
                            Math.max(hit[0], hit[1])));
                }
            }
        }

        // 6) 中心跨版广告只能在最中间两版
        int cl = Imposition.centerLeft(n);
        int cr = Imposition.centerRight(n);
        Set<String> centerIds = new HashSet<>();
        for (Ad ad : ads) {
            if (ad.isCenterSpread()) {
                centerIds.add(ad.getId());
                Placement p = placementById.get(ad.getId());
                if (p == null) {
                    continue;
                }
                List<Integer> expect = List.of(cl, cr);
                if (p.getType() != Placement.Type.CENTER_SPREAD
                        || !p.getPages().equals(expect)) {
                    v.add(new Violation("CENTER_SPREAD_POSITION",
                            "中心跨版广告[" + ad.getId() + "]必须落在最中间两版 P" + cl + "+P" + cr
                                    + ",实际 pages=" + p.getPages() + " type=" + p.getType(), cl));
                }
            }
        }

        return v;
    }

    private void checkItemSpecificRules(Edition edition, ContentItem item, Placement p,
                                        int n, List<Violation> v) {
        if (item instanceof Article article) {
            if (p.getType() == Placement.Type.ARTICLE_JUMP) {
                if (!article.isContinuable()) {
                    v.add(new Violation("JUMP_NOT_ALLOWED",
                            "短稿[" + item.getId() + "]不允许转版", p.getPages().get(0)));
                }
                if (p.getPages().size() != 2 || p.getAreas().size() != 2) {
                    v.add(new Violation("JUMP_TWICE_OR_MALFORMED",
                            "长稿[" + item.getId() + "]转版只能有起/续两个块(只转一次),实际 "
                                    + p.getPages(), p.getPages().get(0)));
                } else if (p.getPages().get(1) <= p.getPages().get(0)) {
                    v.add(new Violation("JUMP_MUST_GO_FORWARD",
                            "长稿[" + item.getId() + "]续版必须在起版之后: P"
                                    + p.getPages().get(0) + " -> P" + p.getPages().get(1),
                            p.getPages().get(1)));
                }
            } else if (p.getType() == Placement.Type.SINGLE_PAGE) {
                if (p.getPages().size() != 1) {
                    v.add(new Violation("SINGLE_PLACEMENT_MALFORMED",
                            "单版素材[" + item.getId() + "]应有且仅有一个版", p.getPages().get(0)));
                }
            } else {
                v.add(new Violation("PLACEMENT_TYPE_MISMATCH",
                        "素材[" + item.getId() + "]类型 " + item.kind() + " 不应使用 " + p.getType(),
                        p.getPages().get(0)));
            }
        } else if (item instanceof Ad ad && ad.isCenterSpread()) {
            if (p.getType() != Placement.Type.CENTER_SPREAD) {
                v.add(new Violation("CENTER_SPREAD_TYPE",
                        "中心跨版广告[" + item.getId() + "]必须使用 CENTER_SPREAD 决策", p.getPages().get(0)));
            }
        } else {
            if (p.getType() != Placement.Type.SINGLE_PAGE) {
                v.add(new Violation("NON_ARTICLE_SPLIT",
                        "素材[" + item.getId() + "](" + item.kind() + ")不可拆分,却使用了 " + p.getType(),
                        p.getPages().get(0)));
            }
        }
    }

    public void requireValid(Edition edition, LayoutPlan plan) {
        List<Violation> violations = validate(edition, plan);
        if (!violations.isEmpty()) {
            StringBuilder sb = new StringBuilder("方案未通过约束校验:\n");
            for (Violation vv : violations) {
                sb.append("  ").append(vv).append('\n');
            }
            throw new IllegalStateException(sb.toString());
        }
    }
}
