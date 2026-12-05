package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.AdSpec;
import com.metrodaily.layout.model.Article;
import com.metrodaily.layout.model.ColorRequirement;
import com.metrodaily.layout.model.LayoutPlan;
import com.metrodaily.layout.model.LayoutRequest;
import com.metrodaily.layout.model.PressSpec;
import com.metrodaily.layout.model.SolveResult;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Larger editions and press-deadline behaviour beyond the small unit cases. */
class ScalabilityTest {

    private LayoutRequest bigRequest(int articleCount, long deadlineMillis) {
        List<Article> articles = new ArrayList<>();
        List<AdSpec> ads = new ArrayList<>();
        for (int i = 0; i < articleCount; i++) {
            ColorRequirement color = i % 4 == 0
                    ? ColorRequirement.COLOR_REQUIRED
                    : ColorRequirement.BLACK_ONLY;
            articles.add(new Article("art-" + i, 60 + (i % 5) * 25, color, i % 2 == 0, i));
        }
        for (int i = 0; i < 12; i++) {
            String group = i % 3 == 0 ? "g" + (i % 3) : null;
            ads.add(AdSpec.singlePage("ad-" + i, 40 + (i % 4) * 10,
                    i % 5 == 0 ? ColorRequirement.COLOR_REQUIRED : ColorRequirement.BLACK_ONLY,
                    group, 100 + i * 25));
        }
        return new LayoutRequest(articles, List.of(), ads,
                new PressSpec(2, 16, 8), 200, TimeUnit.MILLISECONDS.toNanos(deadlineMillis));
    }

    @Test
    void largeEditionFinishesInsideDeadlineAndStaysValid() {
        LayoutRequest request = bigRequest(40, 4000);
        long start = System.nanoTime();
        SolveResult result = new BacktrackingSolver().solve(request);
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000L;

        assertTrue(result.isFeasible(), "a 40-article edition must be solvable");
        assertTrue(elapsedMillis <= 4000, "must respect press deadline, took " + elapsedMillis + "ms");
        LayoutPlan plan = result.plan();
        assertTrue(plan.pageCount() % 4 == 0);
        assertTrue(plan.pageCount() <= request.press().maxPages());
        List<String> violations = LayoutValidator.validate(plan, request.articles(),
                request.images(), request.ads(), request.press(), request.pageCapacity());
        assertTrue(violations.isEmpty(), violations::toString);
    }

    @Test
    void veryTightDeadlineStillReturnsAValidBestEffortOrInfeasible() {
        LayoutRequest request = bigRequest(40, 5);
        SolveResult result = new BacktrackingSolver(50_000L).solve(request);
        if (result.isFeasible()) {
            List<String> violations = LayoutValidator.validate(result.plan(), request.articles(),
                    request.images(), request.ads(), request.press(), request.pageCapacity());
            assertTrue(violations.isEmpty(), violations::toString);
        }
    }

    @Test
    void greedyScalesLinearlyAndAlwaysStaysValid() {
        LayoutRequest request = bigRequest(40, 4000);
        long start = System.nanoTime();
        SolveResult result = new GreedySolver().solve(request);
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000L;

        assertTrue(result.isFeasible());
        assertTrue(elapsedMillis < 1000, "greedy should stay fast, took " + elapsedMillis + "ms");
        List<String> violations = LayoutValidator.validate(result.plan(), request.articles(),
                request.images(), request.ads(), request.press(), request.pageCapacity());
        assertTrue(violations.isEmpty(), violations::toString);
    }
}
