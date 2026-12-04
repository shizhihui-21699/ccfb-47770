package com.ccfb.press.engine;

import com.ccfb.press.model.Ad;
import com.ccfb.press.model.Article;
import com.ccfb.press.model.ContentItem;
import com.ccfb.press.model.Edition;
import com.ccfb.press.model.LayoutConfig;
import com.ccfb.press.model.LayoutPlan;
import com.ccfb.press.model.Photo;
import com.ccfb.press.model.Placement;
import com.ccfb.press.model.PlanMetrics;
import com.ccfb.press.press.Imposition;
import com.ccfb.press.press.PageValues;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 固定总版数 N 的落版约束搜索。
 *
 * <p>这是一个有限的 DFS 回溯求解器:
 * <ul>
 *   <li>变量 = 每个素材的落版决策(中心跨版广告限定中两版;长稿可整块或"起版+后转续版",
 *       转版断点在可行区间内取少量规整代表值——端点/中点,对应版面在栏尾处断稿的实际做法);</li>
 *   <li>候选值在生成时即满足容量与竞品相邻约束;</li>
 *   <li>候选按与优化目标一致的启发式排序:彩版聚类(先消除"被带彩的空彩版"/不新增彩对)
 *       → 最佳适应(减少碎片化) → 广告版位价值;</li>
 *   <li>每个完整叶节点装配方案,按字典序目标
 *       (彩版数 → 浪费彩版数 → 广告版位价值)保留最优;</li>
 *   <li>节点数/墙钟双预算保证开印时限;预算耗尽时返回已找到的最优叶,
 *       若无叶则用同套候选逻辑的贪心构造兜底。</li>
 * </ul>
 */
public final class PlacementSearch {

    /** 一个候选决策及其启发式分(仅用于排序,不参与正确性)。 */
    private static final class Candidate {
        final Placement placement;
        final long score;

        Candidate(Placement placement, long score) {
            this.placement = placement;
            this.score = score;
        }
    }

    private final Edition edition;
    private final int n;
    private final int cap;
    private final LayoutConfig config;
    private final PlanAssembler assembler = new PlanAssembler();

    private int[] used;
    /** 每个版上的彩色块数量(支持同版多个彩色素材的计数回退)。 */
    private int[] colorBlockCount;
    /** 竞品组 -> 已放置广告占用的版号集合(每个元素是一条广告的 pages)。 */
    private final Map<String, List<List<Integer>>> rivalSets = new HashMap<>();
    private final List<Placement> decisions = new ArrayList<>();
    private final List<ContentItem> variables = new ArrayList<>();

    private long deadlineNanos;
    private int nodes;
    private boolean budgetHit;

    /** 已发现最优叶对应的完整决策(叶节点只用于比较指标,最终用总搜索统计重新装配)。 */
    private List<Placement> bestDecisions;
    private PlanMetrics bestMetrics;

    public PlacementSearch(Edition edition, int pageCount) {
        this(edition, pageCount, edition.getConfig());
    }

    public PlacementSearch(Edition edition, int pageCount, LayoutConfig config) {
        this.edition = edition;
        this.n = pageCount;
        this.cap = edition.getPageCapacity();
        this.config = config;
    }

    public SearchOutcome run() {
        long start = System.nanoTime();
        resetState();
        orderVariables();
        this.deadlineNanos = start + config.getTimeBudgetMs() * 1_000_000L;
        dfs(0);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        int totalNodes = nodes;

        LayoutPlan result;
        String mode = "DFS";
        if (bestDecisions != null) {
            result = assembler.assemble(edition, n, bestDecisions,
                    elapsedMs, totalNodes, "DFS", List.of());
        } else {
            resetState();
            result = greedyConstruct();
            mode = "GREEDY_FALLBACK";
        }
        boolean exhaustive = !budgetHit;
        return new SearchOutcome(n, result != null, result, totalNodes, budgetHit,
                elapsedMs, mode, exhaustive);
    }

    private void resetState() {
        used = new int[n + 1];
        colorBlockCount = new int[n + 1];
        rivalSets.clear();
        decisions.clear();
        nodes = 0;
        budgetHit = false;
        bestDecisions = null;
        bestMetrics = null;
    }

    /** 变量顺序:约束最紧/最不可放后的先决策(中心跨版 → 竞品广告 → 长稿 → 彩色 → 稿件 → 图片 → 普通广告)。 */
    private void orderVariables() {
        variables.clear();
        variables.addAll(edition.allItems());
        variables.sort(Comparator
                .comparingInt(this::variableRank)
                .thenComparing(ContentItem::getArea, Comparator.reverseOrder())
                .thenComparing(ContentItem::getId));
    }

    private int variableRank(ContentItem item) {
        if (item instanceof Ad ad && ad.isCenterSpread()) {
            return 0;
        }
        if (item instanceof Ad ad && ad.getCompetitorGroup() != null) {
            return 1;
        }
        if (item instanceof Article article && article.isContinuable()) {
            return 2;
        }
        if (item.isColor()) {
            return 3;
        }
        if (item instanceof Article) {
            return 4;
        }
        if (item instanceof Photo) {
            return 5;
        }
        return 6;
    }

    // ------------------------------------------------------------------ DFS

    private void dfs(int idx) {
        if (budgetHit) {
            return;
        }
        nodes++;
        if (nodes > config.getNodeBudget() || System.nanoTime() > deadlineNanos) {
            budgetHit = true;
            return;
        }
        if (idx == variables.size()) {
            recordLeaf();
            return;
        }
        ContentItem item = variables.get(idx);
        if (pruneImpossible(idx)) {
            return;
        }
        List<Candidate> candidates = generateCandidates(item);
        if (candidates.isEmpty()) {
            return;
        }
        candidates.sort(Comparator.comparingLong((Candidate c) -> c.score).reversed());
        for (Candidate c : candidates) {
            if (budgetHit) {
                return;
            }
            apply(item, c.placement);
            decisions.add(c.placement);
            dfs(idx + 1);
            decisions.remove(decisions.size() - 1);
            undo(item, c.placement);
        }
    }

    /** 廉价前向剪枝:剩余总面积超总空余;或某个不可拆分素材放不下任何一版。 */
    private boolean pruneImpossible(int idx) {
        int freeTotal = 0;
        int maxFree = 0;
        for (int p = 1; p <= n; p++) {
            int free = cap - used[p];
            freeTotal += free;
            maxFree = Math.max(maxFree, free);
        }
        int remainingArea = 0;
        for (int i = idx; i < variables.size(); i++) {
            ContentItem it = variables.get(i);
            remainingArea += it.getArea();
            boolean splittable = (it instanceof Article a && a.isContinuable())
                    || (it instanceof Ad ad && ad.isCenterSpread());
            if (!splittable && it.getArea() > maxFree) {
                return true;
            }
        }
        return remainingArea > freeTotal;
    }

    private void recordLeaf() {
        // 叶方案的搜索统计先置 0;run() 结束时会用总节点/总耗时按最优决策重新装配。
        LayoutPlan leaf = assembler.assemble(edition, n, List.copyOf(decisions),
                0L, nodes, "DFS", List.of());
        if (bestMetrics == null || isBetter(leaf.getMetrics(), bestMetrics)) {
            bestMetrics = leaf.getMetrics();
            bestDecisions = List.copyOf(decisions);
        }
    }

    /** 字典序目标比较:返回 true 表示 m1 优于 m2。 */
    private boolean isBetter(PlanMetrics m1, PlanMetrics m2) {
        int c = Integer.compare(m1.getColorPages(), m2.getColorPages());
        if (c != 0) {
            return c < 0;
        }
        c = Integer.compare(m1.getWastedColorPages(), m2.getWastedColorPages());
        if (c != 0) {
            return c < 0;
        }
        // 版式取舍:同等彩版代价下,优先消除整版空白、让各版负载更均衡(可交付的报纸不应有空白版)
        c = Integer.compare(m1.getEmptyPages(), m2.getEmptyPages());
        if (c != 0) {
            return c < 0;
        }
        c = Long.compare(m1.getLoadSquareSum(), m2.getLoadSquareSum());
        if (c != 0) {
            return c < 0;
        }
        c = Long.compare(m1.getAdQualityScore(), m2.getAdQualityScore());
        if (c != 0) {
            return c > 0;
        }
        return false;
    }

    // ------------------------------------------------------------- 候选生成

    private List<Candidate> generateCandidates(ContentItem item) {
        if (item instanceof Ad ad && ad.isCenterSpread()) {
            return centerCandidates(ad);
        }
        if (item instanceof Article article && article.isContinuable()) {
            return jumpableArticleCandidates(article);
        }
        return atomicCandidates(item);
    }

    /** 中心跨版广告:版位固定为最中间两版,枚举跨版面积分割的规整断点。 */
    private List<Candidate> centerCandidates(Ad ad) {
        int cl = Imposition.centerLeft(n);
        int cr = Imposition.centerRight(n);
        int a = ad.getArea();
        int freeLeft = cap - used[cl];
        int freeRight = cap - used[cr];
        int lo = Math.max(1, a - freeRight);
        int hi = Math.min(a - 1, freeLeft);
        List<Candidate> out = new ArrayList<>();
        for (int x : splitPoints(lo, hi, a)) {
            Placement p = new Placement(ad.getId(), Placement.Type.CENTER_SPREAD,
                    List.of(cl, cr), List.of(x, a - x));
            if (!rivalConflict(ad, p)) {
                out.add(new Candidate(p, heuristic(ad, p)));
            }
        }
        return out;
    }

    /** 可转版长稿:整块候选 + 所有 p<q 的后转候选(断点取代表值)。 */
    private List<Candidate> jumpableArticleCandidates(Article article) {
        int a = article.getArea();
        List<Candidate> out = new ArrayList<>();
        if (a <= cap) {
            for (int p = 1; p <= n; p++) {
                if (used[p] + a <= cap) {
                    Placement pl = new Placement(article.getId(), Placement.Type.SINGLE_PAGE,
                            List.of(p), List.of(a));
                    out.add(new Candidate(pl, heuristic(article, pl)));
                }
            }
        }
        for (int p = 1; p <= n; p++) {
            for (int q = p + 1; q <= n; q++) {
                int freeP = cap - used[p];
                int freeQ = cap - used[q];
                int lo = Math.max(1, a - freeQ);
                int hi = Math.min(a - 1, freeP);
                if (lo > hi) {
                    continue;
                }
                for (int x : splitPoints(lo, hi, a)) {
                    Placement pl = new Placement(article.getId(), Placement.Type.ARTICLE_JUMP,
                            List.of(p, q), List.of(x, a - x));
                    out.add(new Candidate(pl, heuristic(article, pl)));
                }
            }
        }
        return out;
    }

    /** 不可拆分素材(图片/普通广告/短稿):逐版找容量足够且无竞品冲突的位置。 */
    private List<Candidate> atomicCandidates(ContentItem item) {
        int a = item.getArea();
        List<Candidate> out = new ArrayList<>();
        for (int p = 1; p <= n; p++) {
            if (used[p] + a > cap) {
                continue;
            }
            Placement pl = new Placement(item.getId(), Placement.Type.SINGLE_PAGE,
                    List.of(p), List.of(a));
            if (!rivalConflict(item, pl)) {
                out.add(new Candidate(pl, heuristic(item, pl)));
            }
        }
        return out;
    }

    /**
     * 转版/跨版面积分割的代表断点:可行区间 [lo,hi] 内取端点、中点与半幅点(若可行),
     * 去重并升序。区间很窄时自然退化为全枚举。
     */
    private List<Integer> splitPoints(int lo, int hi, int totalArea) {
        Set<Integer> pts = new LinkedHashSet<>();
        pts.add(lo);
        pts.add(hi);
        pts.add((lo + hi) / 2);
        int half = totalArea / 2;
        if (half >= lo && half <= hi) {
            pts.add(half);
        }
        List<Integer> sorted = new ArrayList<>(pts);
        sorted.sort(Integer::compareTo);
        return sorted;
    }

    /** 竞品相邻/同版判定:与已放置的同组广告版号集合距离不得 <=1。 */
    private boolean rivalConflict(ContentItem item, Placement p) {
        if (!(item instanceof Ad ad) || ad.getCompetitorGroup() == null) {
            return false;
        }
        List<List<Integer>> placed = rivalSets.get(ad.getCompetitorGroup());
        if (placed == null) {
            return false;
        }
        for (List<Integer> other : placed) {
            for (int x : p.getPages()) {
                for (int y : other) {
                    if (Math.abs(x - y) <= 1) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * 候选启发式分(越大越优先),与字典序优化目标同方向,用于决定 DFS 先探索哪些分支:
     * 彩版聚类分(最高权重:补彩对空缺/并入已激活彩对) &gt; 负载均衡(放置后各版负载平方和越小越好,
     * 同时让转版断点趋向中分、把素材扩散到空版) &gt; 广告版位价值。
     * 容量与竞品约束在生成候选时已硬性过滤,故均衡偏好不会产生非法候选。
     */
    private long heuristic(ContentItem item, Placement p) {
        int cluster = 0;
        if (item.isColor()) {
            for (int i = 0; i < p.getPages().size(); i++) {
                int page = p.getPages().get(i);
                int mate = Imposition.mate(page);
                boolean mateHasColor = colorBlockCount[mate] > 0;
                boolean pageHasColor = colorBlockCount[page] > 0;
                if (mateHasColor && !pageHasColor) {
                    cluster += 100; // 把彩色内容补到已被带彩的对应版 -> 消除一个浪费彩版
                } else if (pageHasColor || mateHasColor) {
                    cluster += 40;  // 并入已激活套色对 -> 不新增彩对/彩版
                } else {
                    cluster += 10;  // 新开套色对(彩色需求不可避免)
                }
            }
        }
        long score = (long) cluster * 10_000_000L;

        long balanceSquare = 0L;
        long adValue = 0L;
        for (int i = 0; i < p.getPages().size(); i++) {
            int page = p.getPages().get(i);
            int area = p.getAreas().get(i);
            int resultingLoad = used[page] + area;
            balanceSquare += (long) resultingLoad * resultingLoad;
            if (item instanceof Ad) {
                adValue += (long) area * PageValues.weight(page, n);
            }
        }
        score -= balanceSquare * 100L;
        score += adValue;
        return score;
    }

    // ------------------------------------------------------------- 状态回退

    private void apply(ContentItem item, Placement p) {
        for (int i = 0; i < p.getPages().size(); i++) {
            int page = p.getPages().get(i);
            used[page] += p.getAreas().get(i);
            if (item.isColor()) {
                colorBlockCount[page]++;
            }
        }
        if (item instanceof Ad ad && ad.getCompetitorGroup() != null) {
            rivalSets.computeIfAbsent(ad.getCompetitorGroup(), k -> new ArrayList<>())
                    .add(p.getPages());
        }
    }

    private void undo(ContentItem item, Placement p) {
        for (int i = 0; i < p.getPages().size(); i++) {
            int page = p.getPages().get(i);
            used[page] -= p.getAreas().get(i);
            if (item.isColor()) {
                colorBlockCount[page]--;
            }
        }
        if (item instanceof Ad ad && ad.getCompetitorGroup() != null) {
            List<List<Integer>> list = rivalSets.get(ad.getCompetitorGroup());
            if (list != null && !list.isEmpty()) {
                list.remove(list.size() - 1);
            }
        }
    }

    // ------------------------------------------------------------- 贪心兜底

    /** 不回溯的构造:每步取启发式最优可行候选;走不通则返回 null。 */
    private LayoutPlan greedyConstruct() {
        orderVariables();
        List<Placement> greedyDecisions = new ArrayList<>();
        for (ContentItem item : variables) {
            List<Candidate> candidates = generateCandidates(item);
            if (candidates.isEmpty()) {
                return null;
            }
            candidates.sort(Comparator.comparingLong((Candidate c) -> c.score).reversed());
            Candidate chosen = candidates.get(0);
            apply(item, chosen.placement);
            greedyDecisions.add(chosen.placement);
        }
        return assembler.assemble(edition, n, greedyDecisions, 0L, nodes, "GREEDY_FALLBACK", List.of());
    }
}
