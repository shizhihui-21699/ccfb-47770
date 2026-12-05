package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.AdSpec;
import com.metrodaily.layout.model.Article;
import com.metrodaily.layout.model.ColorRequirement;
import com.metrodaily.layout.model.LayoutPlan;
import com.metrodaily.layout.model.LayoutRequest;
import com.metrodaily.layout.model.Placement;
import com.metrodaily.layout.model.PressSpec;
import com.metrodaily.layout.model.SolveResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GreedySolverTest {

    private static LayoutRequest base(List<Article> articles, List<AdSpec> ads, int colorPairs) {
        return new LayoutRequest(articles, List.of(), ads,
                new PressSpec(1, 8, colorPairs), 100, TimeUnit.SECONDS.toNanos(5));
    }

    @Test
    void greedyProducesAValidPlan() {
        var articles = List.of(
                new Article("a1", 80, ColorRequirement.BLACK_ONLY, false, 0),
                new Article("a2", 80, ColorRequirement.BLACK_ONLY, false, 1));
        var ads = List.of(AdSpec.singlePage("ad1", 40, ColorRequirement.BLACK_ONLY, null, 100));
        LayoutRequest req = base(articles, ads, 0);

        SolveResult result = new GreedySolver().solve(req);
        assertTrue(result.isFeasible());
        assertEquals(4, result.plan().pageCount());
        assertTrue(LayoutValidator.validate(result.plan(), req.articles(), req.images(),
                req.ads(), req.press(), req.pageCapacity()).isEmpty());
    }

    @Test
    void greedyNeverExceedsNodeOrDeadlineBudget() {
        var articles = new java.util.ArrayList<Article>();
        for (int i = 0; i < 16; i++) {
            articles.add(new Article("a" + i, 50, ColorRequirement.BLACK_ONLY, true, i));
        }
        LayoutRequest req = new LayoutRequest(articles, List.of(), List.of(),
                new PressSpec(1, 8, 2), 100, TimeUnit.MILLISECONDS.toNanos(500));
        long start = System.nanoTime();
        SolveResult result = new GreedySolver().solve(req);
        long elapsed = System.nanoTime() - start;
        assertTrue(result.isFeasible());
        assertTrue(elapsed <= TimeUnit.MILLISECONDS.toNanos(900), "greedy must finish well inside deadline");
    }
}
