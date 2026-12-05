package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.AdSpec;
import com.metrodaily.layout.model.Article;
import com.metrodaily.layout.model.ColorRequirement;
import com.metrodaily.layout.model.ImageItem;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Full-night scenarios exercising every press rule in one plan. */
class EndToEndLayoutTest {

    private static List<Placement> placementsOf(LayoutPlan plan, String itemId) {
        return plan.pages().stream()
                .flatMap(p -> p.placements().stream())
                .filter(p -> p.itemId().equals(itemId))
                .toList();
    }

    private LayoutRequest realisticRequest() {
        List<Article> articles = List.of(
                new Article("lead", 90, ColorRequirement.COLOR_REQUIRED, false, 0),
                new Article("politics", 140, ColorRequirement.BLACK_ONLY, true, 1),
                new Article("economy", 80, ColorRequirement.BLACK_ONLY, false, 2),
                new Article("sports", 70, ColorRequirement.BLACK_ONLY, false, 3),
                new Article("culture", 60, ColorRequirement.COLOR_REQUIRED, false, 4));
        List<ImageItem> images = List.of(
                new ImageItem("lead-photo", 50, ColorRequirement.COLOR_REQUIRED, "lead"),
                new ImageItem("sports-photo", 40, ColorRequirement.BLACK_ONLY, "sports"));
        List<AdSpec> ads = List.of(
                AdSpec.centerSpread("center-car", 40, 40, ColorRequirement.BLACK_ONLY, "auto", 800),
                AdSpec.singlePage("telco-a", 50, ColorRequirement.COLOR_REQUIRED, "telco", 500),
                AdSpec.singlePage("telco-b", 50, ColorRequirement.BLACK_ONLY, "telco", 300),
                AdSpec.singlePage("bank", 60, ColorRequirement.BLACK_ONLY, null, 250));
        return new LayoutRequest(articles, images, ads,
                new PressSpec(1, 8, 4), 200, TimeUnit.SECONDS.toNanos(5));
    }

    @Test
    void fullNightPlanSatisfiesEveryRule() {
        LayoutRequest req = realisticRequest();
        SolveResult result = new BacktrackingSolver().solve(req);
        assertTrue(result.isFeasible());
        LayoutPlan plan = result.plan();

        List<String> violations = LayoutValidator.validate(plan, req.articles(), req.images(),
                req.ads(), req.press(), req.pageCapacity());
        assertTrue(violations.isEmpty(), violations::toString);

        // multiple of 4
        assertEquals(0, plan.pageCount() % 4);

        // all editorial placed exactly, jump at most once forward
        for (Article a : req.articles()) {
            List<Placement> ps = placementsOf(plan, a.id());
            assertTrue(ps.size() >= 1 && ps.size() <= 2);
            if (ps.size() == 2) {
                assertTrue(a.jumpable());
                int head = ps.get(0).page();
                int tail = ps.get(1).page();
                assertTrue(tail > head);
            }
        }
        for (ImageItem i : req.images()) {
            assertEquals(1, placementsOf(plan, i.id()).size());
        }

        // centre spread on middle pages
        int[] middle = PrintingRules.centerPages(plan.pageCount());
        List<Integer> centerPages = placementsOf(plan, "center-car").stream()
                .map(Placement::page).sorted().toList();
        assertEquals(List.of(middle[0], middle[1]), centerPages);

        // competitor separation
        int pa = placementsOf(plan, "telco-a").get(0).page();
        int pb = placementsOf(plan, "telco-b").get(0).page();
        assertTrue(Math.abs(pa - pb) >= 2);

        // colour pairing symmetry
        for (int p = 0; p < plan.pageCount(); p++) {
            assertEquals(plan.pages().get(p).color(),
                    plan.pages().get(PrintingRules.matePage(p, plan.pageCount())).color());
        }
    }

    @Test
    void soldColorAdIsKeptEvenWhenItOpensAFreshColourPair() {
        // Pair 0 is fully occupied by two full-page colour articles, so the colour ad must open
        // pair 1, colouring a mate page that only holds black-only editorial. Revenue wins.
        List<Article> articles = List.of(
                new Article("c1", 100, ColorRequirement.COLOR_REQUIRED, false, 0),
                new Article("c2", 100, ColorRequirement.COLOR_REQUIRED, false, 1),
                new Article("b1", 100, ColorRequirement.BLACK_ONLY, false, 2),
                new Article("b2", 60, ColorRequirement.BLACK_ONLY, false, 3));
        AdSpec colorAd = AdSpec.singlePage("c-ad", 40, ColorRequirement.COLOR_REQUIRED, null, 700);
        LayoutRequest req = new LayoutRequest(articles, List.of(), List.of(colorAd),
                new PressSpec(1, 8, 3), 100, TimeUnit.SECONDS.toNanos(5));

        SolveResult result = new BacktrackingSolver().solve(req);
        assertTrue(result.isFeasible());
        LayoutPlan plan = result.plan();
        assertTrue(LayoutValidator.validate(plan, req.articles(), req.images(),
                req.ads(), req.press(), req.pageCapacity()).isEmpty());
        assertFalse(plan.droppedAdIds().contains("c-ad"));
        assertEquals(700, plan.adValuePlaced());
        assertEquals(2, plan.colorPairsEnabled());
        assertTrue(plan.colorWastedPages() >= 1);
    }

    @Test
    void solverIsDeterministicAcrossRuns() {
        LayoutRequest req = realisticRequest();
        SolveResult first = new BacktrackingSolver(500_000L).solve(req);
        SolveResult second = new BacktrackingSolver(500_000L).solve(req);
        assertEquals(first.plan().pageCount(), second.plan().pageCount());
        assertEquals(first.plan().adValuePlaced(), second.plan().adValuePlaced());
        assertEquals(first.plan().colorPairsEnabled(), second.plan().colorPairsEnabled());
        assertEquals(first.plan().jumpCount(), second.plan().jumpCount());
        for (int p = 0; p < first.plan().pageCount(); p++) {
            var a = first.plan().pages().get(p).placements();
            var b = second.plan().pages().get(p).placements();
            assertEquals(a.size(), b.size());
            for (int i = 0; i < a.size(); i++) {
                assertEquals(a.get(i).itemId(), b.get(i).itemId());
                assertEquals(a.get(i).size(), b.get(i).size());
            }
        }
    }
}
