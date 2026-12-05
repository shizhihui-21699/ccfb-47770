package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.AdSpec;
import com.metrodaily.layout.model.ColorRequirement;
import com.metrodaily.layout.model.ItemType;
import com.metrodaily.layout.model.LayoutPlan;
import com.metrodaily.layout.model.Page;
import com.metrodaily.layout.model.Placement;
import com.metrodaily.layout.model.PressSpec;
import com.metrodaily.layout.model.Sheet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Mutable state shared by the greedy and backtracking solvers for one fixed page count.
 * Every placement rule here mirrors {@link LayoutValidator}, which re-checks the final plan.
 */
public final class SearchState {

    /** A candidate page; {@code split} carries the remainder size when an article jumps. */
    public record Candidate(int page, boolean split, int splitRemainder) {
    }

    /** Full state capture used by branch-and-bound around the ad phase. */
    public static final class Snapshot {
        final int[] used;
        final boolean[] pageColor;
        final boolean[] pairEnabled;
        final List<List<Placement>> placements;
        final Map<String, Integer> articleFirstPage;
        final Map<String, Integer> articlePartCount;
        final Set<String> jumpedArticles;
        final Map<String, List<Integer>> groupPages;
        final int enabledPairs;
        final int colorWastedPages;
        final int jumpCount;
        final int adValuePlaced;

        private Snapshot(int[] used, boolean[] pageColor, boolean[] pairEnabled,
                         List<List<Placement>> placements,
                         Map<String, Integer> articleFirstPage,
                         Map<String, Integer> articlePartCount,
                         Set<String> jumpedArticles,
                         Map<String, List<Integer>> groupPages,
                         int enabledPairs, int colorWastedPages, int jumpCount, int adValuePlaced) {
            this.used = used;
            this.pageColor = pageColor;
            this.pairEnabled = pairEnabled;
            this.placements = placements;
            this.articleFirstPage = articleFirstPage;
            this.articlePartCount = articlePartCount;
            this.jumpedArticles = jumpedArticles;
            this.groupPages = groupPages;
            this.enabledPairs = enabledPairs;
            this.colorWastedPages = colorWastedPages;
            this.jumpCount = jumpCount;
            this.adValuePlaced = adValuePlaced;
        }
    }

    private final int pageCount;
    private final int pageCapacity;
    private final PressSpec press;
    private final int[] used;
    private final boolean[] pageColor;
    private final boolean[] pairEnabled;
    private final List<List<Placement>> placements;
    private final Map<String, Integer> articleFirstPage = new HashMap<>();
    private final Map<String, Integer> articlePartCount = new HashMap<>();
    private final Set<String> jumpedArticles = new HashSet<>();
    private final Map<String, List<Integer>> groupPages = new HashMap<>();

    private int enabledPairs;
    private int colorWastedPages;
    private int jumpCount;
    private int adValuePlaced;
    private int totalAdValue;
    private long nodes;
    private final long deadline;

    public SearchState(int pageCount, int pageCapacity, PressSpec press, long deadline) {
        this.pageCount = pageCount;
        this.pageCapacity = pageCapacity;
        this.press = press;
        this.deadline = deadline;
        this.used = new int[pageCount];
        this.pageColor = new boolean[pageCount];
        this.pairEnabled = new boolean[pageCount / 2];
        this.placements = new ArrayList<>(pageCount);
        for (int p = 0; p < pageCount; p++) {
            placements.add(new ArrayList<>());
        }
    }

    public int pageCount() {
        return pageCount;
    }

    public long nodes() {
        return nodes;
    }

    public int enabledPairs() {
        return enabledPairs;
    }

    public int colorWastedPages() {
        return colorWastedPages;
    }

    public int jumpCount() {
        return jumpCount;
    }

    public int adValuePlaced() {
        return adValuePlaced;
    }

    public int totalAdValue() {
        return totalAdValue;
    }

    public void setTotalAdValue(int value) {
        this.totalAdValue = value;
    }

    /** Periodic budget check while branching; throws when the press deadline is reached. */
    public void tick() {
        nodes++;
        if ((nodes & 0xFF) == 0 && System.nanoTime() > deadline) {
            throw new SearchDeadlineException();
        }
    }

    // ------------------------------------------------------------------
    // Feasibility
    // ------------------------------------------------------------------

    private boolean pairWithinCapacity(int pairIdx) {
        return pairEnabled[pairIdx] || enabledPairs < press.colorPairCapacity();
    }

    /** Capacity, colour-capacity and per-item structural rules for starting on a page. */
    public boolean isPageFeasible(WorkItem item, int page, int requiredSize) {
        if (page < 0 || page >= pageCount) {
            return false;
        }
        if (used[page] + requiredSize > pageCapacity) {
            return false;
        }
        int pairIdx = PrintingRules.pairIndex(page, pageCount);
        if (item.needsColor() && !pairWithinCapacity(pairIdx)) {
            return false;
        }
        if (item.type() == ItemType.ARTICLE) {
            if (item.continuation()) {
                if (page <= item.headPage()) {
                    return false;
                }
            } else if (articlePartCount.getOrDefault(item.itemId(), 0) >= 2) {
                return false;
            }
        }
        if (item.type() == ItemType.IMAGE && item.linkedArticleId() != null) {
            Integer first = articleFirstPage.get(item.linkedArticleId());
            if (first == null || page < first) {
                return false;
            }
        }
        return true;
    }

    /**
     * Editorial sequence rule: every strictly lower-sequence article must already start
     * on an earlier-or-equal page. Solvers call this before branching on an article.
     */
    public boolean articleSequenceOk(int sequence, int page, Map<String, Integer> sequenceById) {
        for (Map.Entry<String, Integer> e : sequenceById.entrySet()) {
            if (e.getValue() < sequence) {
                Integer started = articleFirstPage.get(e.getKey());
                if (started == null || started > page) {
                    return false;
                }
            }
        }
        return true;
    }

    public boolean competitorOk(String group, int page) {
        if (group == null) {
            return true;
        }
        List<Integer> pages = groupPages.get(group);
        if (pages == null) {
            return true;
        }
        for (int q : pages) {
            if (q == page || PrintingRules.adjacent(q, page)) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------
    // Candidate generation (best first)
    // ------------------------------------------------------------------

    public List<Candidate> editorialCandidates(WorkItem item, Map<String, Integer> sequenceById) {
        List<Candidate> out = new ArrayList<>();
        for (int p = 0; p < pageCount; p++) {
            if (item.type() == ItemType.ARTICLE && !item.continuation()
                    && !articleSequenceOk(item.sequence(), p, sequenceById)) {
                continue;
            }
            if (isPageFeasible(item, p, item.size())) {
                out.add(new Candidate(p, false, 0));
            } else if (item.type() == ItemType.ARTICLE
                    && item.jumpable()
                    && !item.continuation()
                    && articlePartCount.getOrDefault(item.itemId(), 0) == 0
                    && used[p] < pageCapacity) {
                int headSize = pageCapacity - used[p];
                int remainder = item.size() - headSize;
                if (headSize > 0 && remainder > 0 && isPageFeasible(item, p, headSize)) {
                    out.add(new Candidate(p, true, remainder));
                }
            }
        }
        // Full placements always outrank jump splits; among the same kind use the heuristic score.
        // Splitting fragments later pages and burns the one allowed jump, so it is a last resort.
        out.sort(java.util.Comparator
                .comparingInt((Candidate c) -> c.split() ? 1 : 0)
                .thenComparingInt(c -> editorialScore(item, c.page())));
        return out;
    }

    /**
     * Lower score is better. Type-aware because the two kinds of content have different priorities:
     * <ul>
     *   <li>Articles: front-load (small page number) dominates so the editorial reading order stays
     *       feasible. Colour-pair reuse is only a secondary tiebreak; letting colour pair-reuse push
     *       an early article onto a far-away mate page would starve every later sequence.</li>
     *   <li>Images: aggressively reuse already-enabled colour pairs and avoid colouring fresh pairs,
     *       since images have no sequence position of their own.</li>
     * </ul>
     */
    private int editorialScore(WorkItem item, int page) {
        int pairIdx = PrintingRules.pairIndex(page, pageCount);
        if (item.type() == ItemType.IMAGE) {
            int score = 0;
            if (item.needsColor()) {
                score += pairEnabled[pairIdx] ? 0 : 100_000;
            } else {
                score += pairEnabled[pairIdx] ? 50_000 : 0;
            }
            score += page * 100;
            score += Math.abs((pageCapacity - used[page]) - item.size());
            return score;
        }
        // Articles: page position dominates; pair reuse and best-fit only break close ties.
        int score = page * 1_000;
        if (item.needsColor()) {
            score += pairEnabled[pairIdx] ? 0 : 100;
        } else if (pairEnabled[pairIdx]) {
            score += 50; // mild nudge away from colour pages, never enough to jump a page boundary
        }
        score += Math.abs((pageCapacity - used[page]) - item.size()) / 10;
        return score;
    }

    public List<Integer> adCandidates(AdSpec ad) {
        List<Integer> out = new ArrayList<>();
        for (int p = 0; p < pageCount; p++) {
            if (used[p] + ad.size() > pageCapacity) {
                continue;
            }
            int pairIdx = PrintingRules.pairIndex(p, pageCount);
            if (ad.color() == ColorRequirement.COLOR_REQUIRED && !pairWithinCapacity(pairIdx)) {
                continue;
            }
            if (!competitorOk(ad.competitorGroup(), p)) {
                continue;
            }
            out.add(p);
        }
        out.sort((a, b) -> Integer.compare(adScore(ad, a), adScore(ad, b)));
        return out;
    }

    private int adScore(AdSpec ad, int page) {
        int score = 0;
        int pairIdx = PrintingRules.pairIndex(page, pageCount);
        if (ad.color() == ColorRequirement.COLOR_REQUIRED) {
            score += pairEnabled[pairIdx] ? 0 : 1000;
        } else {
            score += pairEnabled[pairIdx] ? 500 : 0;
        }
        score += Math.abs((pageCapacity - used[page]) - ad.size());
        score += page;
        return score;
    }

    public boolean canPlaceCenterSpread(AdSpec ad) {
        int[] center = PrintingRules.centerPages(pageCount);
        if (used[center[0]] + ad.size() > pageCapacity
                || used[center[1]] + ad.rightSize() > pageCapacity) {
            return false;
        }
        if (ad.color() == ColorRequirement.COLOR_REQUIRED) {
            int pair = PrintingRules.pairIndex(center[0], pageCount);
            if (!pairWithinCapacity(pair)) {
                return false;
            }
        }
        return competitorOk(ad.competitorGroup(), center[0])
                && competitorOk(ad.competitorGroup(), center[1]);
    }

    // ------------------------------------------------------------------
    // Mutations
    // ------------------------------------------------------------------

    public Placement placeFragment(WorkItem item, int page, int size, int partIndex) {
        Placement placement = new Placement(
                item.type(), item.itemId(), page, size, partIndex, item.needsColor());
        applyPlacement(placement);
        if (item.type() == ItemType.ARTICLE) {
            articleFirstPage.putIfAbsent(item.itemId(), page);
            articlePartCount.merge(item.itemId(), 1, Integer::sum);
            if (partIndex == 1) {
                jumpedArticles.add(item.itemId());
                jumpCount++;
            }
        }
        return placement;
    }

    public Placement placeAd(AdSpec ad, int page) {
        Placement placement = new Placement(ItemType.ADVERTISEMENT,
                ad.id(), page, ad.size(), 0, ad.color() == ColorRequirement.COLOR_REQUIRED);
        applyPlacement(placement);
        if (ad.competitorGroup() != null) {
            groupPages.computeIfAbsent(ad.competitorGroup(), k -> new ArrayList<>()).add(page);
        }
        adValuePlaced += ad.value();
        return placement;
    }

    public List<Placement> placeCenterSpread(AdSpec ad) {
        int[] center = PrintingRules.centerPages(pageCount);
        Placement left = new Placement(ItemType.ADVERTISEMENT,
                ad.id(), center[0], ad.size(), 0,
                ad.color() == ColorRequirement.COLOR_REQUIRED);
        Placement right = new Placement(ItemType.ADVERTISEMENT,
                ad.id(), center[1], ad.rightSize(), 1,
                ad.color() == ColorRequirement.COLOR_REQUIRED);
        applyPlacement(left);
        applyPlacement(right);
        if (ad.competitorGroup() != null) {
            List<Integer> pages = groupPages.computeIfAbsent(ad.competitorGroup(), k -> new ArrayList<>());
            pages.add(center[0]);
            pages.add(center[1]);
        }
        adValuePlaced += ad.value();
        return List.of(left, right);
    }

    public void removeCenterSpread(AdSpec ad, List<Placement> ps) {
        for (Placement placement : ps) {
            int page = placement.page();
            placements.get(page).remove(placement);
            used[page] -= placement.size();
            recomputePageColor(page);
            if (ad.competitorGroup() != null) {
                groupPages.get(ad.competitorGroup()).remove(Integer.valueOf(page));
            }
        }
        adValuePlaced -= ad.value();
    }

    public void removeAdPlacement(Placement placement, AdSpec ad) {
        int page = placement.page();
        placements.get(page).remove(placement);
        used[page] -= placement.size();
        recomputePageColor(page);
        adValuePlaced -= ad.value();
        if (ad.competitorGroup() != null) {
            groupPages.get(ad.competitorGroup()).remove(Integer.valueOf(page));
        }
    }

    public void removeEditorialPlacement(Placement placement) {
        int page = placement.page();
        placements.get(page).remove(placement);
        used[page] -= placement.size();
        recomputePageColor(page);
        if (placement.type() == ItemType.ARTICLE) {
            int remaining = articlePartCount.merge(placement.itemId(), -1, Integer::sum);
            if (remaining <= 0) {
                articlePartCount.remove(placement.itemId());
                articleFirstPage.remove(placement.itemId());
            }
            if (placement.partIndex() == 1) {
                jumpedArticles.remove(placement.itemId());
                jumpCount--;
            }
        }
    }

    private void applyPlacement(Placement placement) {
        int page = placement.page();
        placements.get(page).add(placement);
        used[page] += placement.size();
        if (placement.color()) {
            enablePair(page);
        }
    }

    private void enablePair(int page) {
        int pairIdx = PrintingRules.pairIndex(page, pageCount);
        if (!pairEnabled[pairIdx]) {
            pairEnabled[pairIdx] = true;
            enabledPairs++;
        }
        // Invariant: both pages of an enabled pair always carry the colour flag together.
        int mate = PrintingRules.matePage(page, pageCount);
        pageColor[page] = true;
        pageColor[mate] = true;
        recomputeWaste();
    }

    private void recomputePageColor(int page) {
        int pairIdx = PrintingRules.pairIndex(page, pageCount);
        int mate = PrintingRules.matePage(page, pageCount);
        boolean pageHasColor = placements.get(page).stream().anyMatch(Placement::color);
        boolean mateHasColor = placements.get(mate).stream().anyMatch(Placement::color);
        if (!pageHasColor && !mateHasColor) {
            if (pairEnabled[pairIdx]) {
                pairEnabled[pairIdx] = false;
                enabledPairs--;
            }
            pageColor[page] = false;
            pageColor[mate] = false;
        } else {
            // One side still demands colour: the whole pair stays colour.
            pairEnabled[pairIdx] = true;
            pageColor[page] = true;
            pageColor[mate] = true;
        }
        recomputeWaste();
    }

    private void recomputeWaste() {
        int waste = 0;
        for (int p = 0; p < pageCount; p++) {
            if (pageColor[p] && placements.get(p).stream().noneMatch(Placement::color)) {
                waste++;
            }
        }
        colorWastedPages = waste;
    }

    // ------------------------------------------------------------------
    // Snapshot / restore
    // ------------------------------------------------------------------

    public Snapshot snapshot() {
        List<List<Placement>> copy = new ArrayList<>(placements.size());
        for (List<Placement> ps : placements) {
            copy.add(new ArrayList<>(ps));
        }
        Map<String, List<Integer>> groupsCopy = new HashMap<>();
        groupPages.forEach((k, v) -> groupsCopy.put(k, new ArrayList<>(v)));
        return new Snapshot(
                Arrays.copyOf(used, used.length),
                Arrays.copyOf(pageColor, pageColor.length),
                Arrays.copyOf(pairEnabled, pairEnabled.length),
                copy,
                new HashMap<>(articleFirstPage),
                new HashMap<>(articlePartCount),
                new HashSet<>(jumpedArticles),
                groupsCopy,
                enabledPairs,
                colorWastedPages,
                jumpCount,
                adValuePlaced
        );
    }

    public void restore(Snapshot s) {
        for (int p = 0; p < pageCount; p++) {
            used[p] = s.used[p];
            pageColor[p] = s.pageColor[p];
        }
        for (int pair = 0; pair < pairEnabled.length; pair++) {
            pairEnabled[pair] = s.pairEnabled[pair];
        }
        placements.clear();
        placements.addAll(s.placements);
        articleFirstPage.clear();
        articleFirstPage.putAll(s.articleFirstPage);
        articlePartCount.clear();
        articlePartCount.putAll(s.articlePartCount);
        jumpedArticles.clear();
        jumpedArticles.addAll(s.jumpedArticles);
        groupPages.clear();
        s.groupPages.forEach((k, v) -> groupPages.put(k, new ArrayList<>(v)));
        enabledPairs = s.enabledPairs;
        colorWastedPages = s.colorWastedPages;
        jumpCount = s.jumpCount;
        adValuePlaced = s.adValuePlaced;
    }

    public boolean hasPlacement(String itemId) {
        for (List<Placement> ps : placements) {
            for (Placement p : ps) {
                if (p.itemId().equals(itemId)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Plan assembly
    // ------------------------------------------------------------------

    public LayoutPlan toPlan(List<String> droppedAdIds) {
        recomputeWaste();
        int neededPairs = 0;
        for (int pair = 0; pair < pairEnabled.length; pair++) {
            if (pairEnabled[pair]) {
                int mate = PrintingRules.matePage(pair, pageCount);
                boolean needed = placements.get(pair).stream().anyMatch(Placement::color)
                        || placements.get(mate).stream().anyMatch(Placement::color);
                if (needed) {
                    neededPairs++;
                }
            }
        }
        List<Page> pages = new ArrayList<>(pageCount);
        for (int p = 0; p < pageCount; p++) {
            Page page = new Page(p, pageCapacity);
            for (Placement placement : placements.get(p)) {
                page.add(placement);
            }
            if (pageColor[p]) {
                page.markColor();
            }
            pages.add(page);
        }
        List<Sheet> sheets = PrintingRules.buildSheets(pageCount, pageColor);
        return new LayoutPlan(
                pageCount,
                pages,
                sheets,
                enabledPairs,
                neededPairs,
                colorWastedPages,
                adValuePlaced,
                totalAdValue,
                jumpCount,
                droppedAdIds
        );
    }
}
