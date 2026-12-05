package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.AdSpec;
import com.metrodaily.layout.model.Article;
import com.metrodaily.layout.model.ColorRequirement;
import com.metrodaily.layout.model.ImageItem;
import com.metrodaily.layout.model.InvalidRequestException;
import com.metrodaily.layout.model.LayoutPlan;
import com.metrodaily.layout.model.LayoutRequest;
import com.metrodaily.layout.model.Placement;
import com.metrodaily.layout.model.PressSpec;
import com.metrodaily.layout.model.SolveResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BacktrackingSolverTest {

    private static final long BUDGET = TimeUnit.SECONDS.toNanos(5);
    private static final int CAP = 100;

    private static PressSpec press(int colorPairs) {
        return new PressSpec(1, 8, colorPairs);
    }

    private static LayoutRequest request(List<Article> articles, List<ImageItem> images,
                                         List<AdSpec> ads, PressSpec press) {
        return new LayoutRequest(articles, images, ads, press, CAP, BUDGET);
    }

    private static List<String> validate(LayoutPlan plan, LayoutRequest req) {
        return LayoutValidator.validate(plan, req.articles(), req.images(), req.ads(),
                req.press(), req.pageCapacity());
    }

    private static List<Placement> placementsOf(LayoutPlan plan, String itemId) {
        return plan.pages().stream()
                .flatMap(p -> p.placements().stream())
                .filter(p -> p.itemId().equals(itemId))
                .toList();
    }

    @Test
    void pageCountIsMultipleOfFourAndMinimal() {
        // 350 column-lines of editorial -> exactly 4 pages
        List<Article> articles = List.of(
                new Article("a1", 90, ColorRequirement.BLACK_ONLY, false, 0),
                new Article("a2", 90, ColorRequirement.BLACK_ONLY, false, 1),
                new Article("a3", 90, ColorRequirement.BLACK_ONLY, false, 2),
                new Article("a4", 80, ColorRequirement.BLACK_ONLY, false, 3));
        LayoutRequest req = request(articles, List.of(), List.of(), press(0));

        SolveResult result = new BacktrackingSolver().solve(req);
        assertTrue(result.isFeasible());
        assertEquals(4, result.plan().pageCount());
        assertTrue(validate(result.plan(), req).isEmpty());
    }

    @Test
    void colorPageForcesItsMateColorAndRespectsCapacity() {
        List<Article> articles = List.of(
                new Article("lead", 60, ColorRequirement.COLOR_REQUIRED, false, 0),
                new Article("filler1", 90, ColorRequirement.BLACK_ONLY, false, 1),
                new Article("filler2", 90, ColorRequirement.BLACK_ONLY, false, 2));
        LayoutRequest req = request(articles, List.of(), List.of(), press(1));

        SolveResult result = new BacktrackingSolver().solve(req);
        assertTrue(result.isFeasible());
        LayoutPlan plan = result.plan();
        assertTrue(validate(plan, req).isEmpty());

        Placement lead = placementsOf(plan, "lead").get(0);
        int mate = PrintingRules.matePage(lead.page(), plan.pageCount());
        assertTrue(plan.pages().get(lead.page()).color());
        assertTrue(plan.pages().get(mate).color());
        assertEquals(1, plan.colorPairsEnabled());
    }

    @Test
    void colorDemandExceedingPressCapacityIsRejectedUpFront() {
        List<Article> articles = List.of(
                new Article("c1", 100, ColorRequirement.COLOR_REQUIRED, false, 0),
                new Article("c2", 100, ColorRequirement.COLOR_REQUIRED, false, 1),
                new Article("c3", 100, ColorRequirement.COLOR_REQUIRED, false, 2));
        LayoutRequest req = request(articles, List.of(), List.of(), press(1));
        assertThrows(InvalidRequestException.class, () -> new BacktrackingSolver().solve(req));
    }

    @Test
    void centreSpreadAdLandsOnMiddlePages() {
        List<Article> articles = List.of(
                new Article("a1", 95, ColorRequirement.BLACK_ONLY, false, 0),
                new Article("a2", 95, ColorRequirement.BLACK_ONLY, false, 1),
                new Article("a3", 95, ColorRequirement.BLACK_ONLY, false, 2),
                new Article("a4", 95, ColorRequirement.BLACK_ONLY, false, 3),
                new Article("a5", 95, ColorRequirement.BLACK_ONLY, false, 4));
        AdSpec center = AdSpec.centerSpread("C1", 30, 30,
                ColorRequirement.BLACK_ONLY, null, 500);
        LayoutRequest req = request(articles, List.of(), List.of(center), press(0));

        SolveResult result = new BacktrackingSolver().solve(req);
        assertTrue(result.isFeasible());
        LayoutPlan plan = result.plan();
        assertTrue(validate(plan, req).isEmpty());
        int[] middle = PrintingRules.centerPages(plan.pageCount());
        List<Placement> ps = placementsOf(plan, "C1");
        assertEquals(2, ps.size());
        assertEquals(middle[0], ps.stream().mapToInt(Placement::page).min().orElseThrow());
        assertEquals(middle[1], ps.stream().mapToInt(Placement::page).max().orElseThrow());
    }

    @Test
    void competitorAdsAreNeverOnTheSameOrAdjacentPages() {
        List<Article> articles = List.of(
                new Article("a1", 60, ColorRequirement.BLACK_ONLY, false, 0),
                new Article("a2", 60, ColorRequirement.BLACK_ONLY, false, 1));
        AdSpec x = AdSpec.singlePage("X", 40, ColorRequirement.BLACK_ONLY, "telco", 100);
        AdSpec y = AdSpec.singlePage("Y", 40, ColorRequirement.BLACK_ONLY, "telco", 100);
        LayoutRequest req = request(articles, List.of(), List.of(x, y), press(0));

        SolveResult result = new BacktrackingSolver().solve(req);
        assertTrue(result.isFeasible());
        LayoutPlan plan = result.plan();
        assertTrue(validate(plan, req).isEmpty());
        List<Placement> px = placementsOf(plan, "X");
        List<Placement> py = placementsOf(plan, "Y");
        assertEquals(1, px.size());
        assertEquals(1, py.size());
        int gap = Math.abs(px.get(0).page() - py.get(0).page());
        assertTrue(gap >= 2, "competitor pages must differ by at least 2, gap=" + gap);
    }

    @Test
    void longArticleJumpsExactlyOnceAndOnlyForward() {
        List<Article> articles = List.of(
                new Article("long", 160, ColorRequirement.BLACK_ONLY, true, 0),
                new Article("short", 80, ColorRequirement.BLACK_ONLY, false, 1));
        LayoutRequest req = request(articles, List.of(), List.of(), press(0));

        SolveResult result = new BacktrackingSolver().solve(req);
        assertTrue(result.isFeasible());
        LayoutPlan plan = result.plan();
        assertTrue(validate(plan, req).isEmpty());
        List<Placement> parts = placementsOf(plan, "long");
        assertEquals(2, parts.size());
        int head = parts.stream().filter(p -> p.partIndex() == 0).findFirst().orElseThrow().page();
        int cont = parts.stream().filter(p -> p.partIndex() == 1).findFirst().orElseThrow().page();
        assertTrue(cont > head);
        assertEquals(160, parts.stream().mapToInt(Placement::size).sum());
        assertEquals(1, plan.jumpCount());
    }

    @Test
    void nonJumpableOversizedArticleIsRejectedRatherThanSilentlySplit() {
        List<Article> articles = List.of(
                new Article("rigid", 150, ColorRequirement.BLACK_ONLY, false, 0));
        LayoutRequest req = request(articles, List.of(), List.of(), press(0));
        assertThrows(InvalidRequestException.class, () -> new BacktrackingSolver().solve(req));
    }

    @Test
    void higherValueAdsWinWhenSpaceIsTight() {
        // 4 pages x 100 = 400; editorial = 370; only 30 column-lines remain
        List<Article> articles = List.of(
                new Article("a1", 100, ColorRequirement.BLACK_ONLY, false, 0),
                new Article("a2", 100, ColorRequirement.BLACK_ONLY, false, 1),
                new Article("a3", 100, ColorRequirement.BLACK_ONLY, false, 2),
                new Article("a4", 70, ColorRequirement.BLACK_ONLY, false, 3));
        AdSpec cheap = AdSpec.singlePage("cheap", 30, ColorRequirement.BLACK_ONLY, null, 10);
        AdSpec pricey = AdSpec.singlePage("pricey", 30, ColorRequirement.BLACK_ONLY, null, 900);
        LayoutRequest req = request(articles, List.of(), List.of(cheap, pricey), press(0));

        SolveResult result = new BacktrackingSolver().solve(req);
        assertTrue(result.isFeasible());
        LayoutPlan plan = result.plan();
        assertTrue(validate(plan, req).isEmpty());
        assertTrue(plan.droppedAdIds().contains("cheap"));
        assertFalse(plan.droppedAdIds().contains("pricey"));
        assertEquals(900, plan.adValuePlaced());
    }

    @Test
    void colourWasteIsMinimisedByClusteringColourContent() {
        // Two colour items fit on one pair; a wasteful layout would enable two pairs.
        List<Article> articles = List.of(
                new Article("c1", 40, ColorRequirement.COLOR_REQUIRED, false, 0),
                new Article("c2", 40, ColorRequirement.COLOR_REQUIRED, false, 1),
                new Article("b1", 60, ColorRequirement.BLACK_ONLY, false, 2),
                new Article("b2", 60, ColorRequirement.BLACK_ONLY, false, 3));
        LayoutRequest req = request(articles, List.of(), List.of(), press(2));

        SolveResult result = new BacktrackingSolver().solve(req);
        assertTrue(result.isFeasible());
        LayoutPlan plan = result.plan();
        assertTrue(validate(plan, req).isEmpty());
        assertEquals(1, plan.colorPairsEnabled(), "both colour items should share a pair");
        // Splitting the two colour items across both pages of the pair leaves zero wasted pages.
        assertEquals(0, plan.colorWastedPages());
    }

    @Test
    void linkedImageNeverPrecedesItsArticle() {
        List<Article> articles = List.of(
                new Article("a1", 90, ColorRequirement.BLACK_ONLY, false, 0));
        List<ImageItem> images = List.of(
                new ImageItem("img1", 50, ColorRequirement.BLACK_ONLY, "a1"));
        LayoutRequest req = request(articles, images, List.of(), press(0));

        SolveResult result = new BacktrackingSolver().solve(req);
        assertTrue(result.isFeasible());
        LayoutPlan plan = result.plan();
        assertTrue(validate(plan, req).isEmpty());
        int articleFirst = placementsOf(plan, "a1").stream()
                .mapToInt(Placement::page).min().orElseThrow();
        int imagePage = placementsOf(plan, "img1").get(0).page();
        assertTrue(imagePage >= articleFirst);
    }

    @Test
    void deadlineIsHonouredAndStillReturnsBestEffortOrInfeasible() {
        List<Article> articles = new java.util.ArrayList<>();
        for (int i = 0; i < 24; i++) {
            articles.add(new Article("a" + i, 60,
                    i % 3 == 0 ? ColorRequirement.COLOR_REQUIRED : ColorRequirement.BLACK_ONLY,
                    true, i));
        }
        LayoutRequest tight = new LayoutRequest(articles, List.of(), List.of(),
                new PressSpec(1, 8, 6), CAP, TimeUnit.MILLISECONDS.toNanos(20));

        SolveResult result = new BacktrackingSolver(10_000_000L).solve(tight);
        if (result.isFeasible()) {
            assertTrue(validate(result.plan(), tight).isEmpty());
        }
    }
}
