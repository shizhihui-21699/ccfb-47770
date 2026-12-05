package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.AdSpec;
import com.metrodaily.layout.model.LayoutPlan;
import com.metrodaily.layout.model.LayoutRequest;
import com.metrodaily.layout.model.Placement;
import com.metrodaily.layout.model.SolveResult;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Deterministic bounded-backtracking greedy allocator.
 *
 * <p>It walks the editorial queue in press order. When the next item has no feasible page it
 * backtracks to the previous item and tries that item's next candidate page. Two caps keep a run
 * linear in practice for the press deadline:</p>
 * <ul>
 *   <li>{@link #MAX_BACKTRACKS} total backtracks per fixed page count, and</li>
 *   <li>{@link #MAX_CANDIDATES_PER_ITEM} candidate pages tried for any single item.</li>
 * </ul>
 * <p>Hitting either cap means this page count is abandoned (the outer loop tries the next
 * multiple of four); it never returns a partial or invalid layout. The branch-and-bound solver
 * remains the stronger optimizer; this one is the predictable, fast fallback.</p>
 */
public final class GreedySolver implements LayoutSolver {

    private static final long MAX_BACKTRACKS = 5_000L;
    private static final int MAX_CANDIDATES_PER_ITEM = 6;

    @Override
    public String name() {
        return "greedy";
    }

    @Override
    public SolveResult solve(LayoutRequest request) {
        long start = System.nanoTime();
        LayoutSupport.validate(request);
        int totalAdValue = request.ads().stream().mapToInt(AdSpec::value).sum();

        for (int n = LayoutSupport.lowerBoundPages(request);
             n <= request.press().maxPages();
             n += 4) {
            SearchState state = new SearchState(n, request.pageCapacity(),
                    request.press(), start + request.deadlineNanos());
            state.setTotalAdValue(totalAdValue);
            if (greedyFixedN(request, state)) {
                List<String> dropped = request.ads().stream().map(AdSpec::id)
                        .filter(id -> !state.hasPlacement(id))
                        .toList();
                LayoutPlan plan = state.toPlan(dropped);
                LayoutSupport.assertValid(plan, request);
                // Greedy is a heuristic: valid and fast, but not proven optimal.
                return new SolveResult(plan, SolveResult.Status.BEST_EFFORT,
                        System.nanoTime() - start, state.nodes(),
                        "greedy feasible at " + n + " pages (not proven optimal)");
            }
        }
        return new SolveResult(null, SolveResult.Status.INFEASIBLE,
                System.nanoTime() - start, 0, "no feasible page count inside press limits");
    }

    /** Try to fill one fixed page count. Returns false only when ordering fails inside the caps. */
    static boolean greedyFixedN(LayoutRequest request, SearchState state) {
        Map<String, Integer> sequenceById = new HashMap<>();
        request.articles().forEach(a -> sequenceById.put(a.id(), a.sequence()));

        List<WorkItem> queue = LayoutSupport.editorialQueue(request);
        long[] backtracksLeft = {MAX_BACKTRACKS};
        boolean editorialOk;
        try {
            editorialOk = backtrackEditorial(request, state, queue, 0, sequenceById, backtracksLeft);
        } catch (SearchDeadlineException e) {
            return false;
        }
        if (!editorialOk) {
            return false;
        }

        for (AdSpec ad : LayoutSupport.normalAdsByValue(request)) {
            state.tick();
            List<Integer> pages = state.adCandidates(ad);
            if (!pages.isEmpty()) {
                state.placeAd(ad, pages.get(0));
            }
            // No feasible page: the ad is dropped (reported in the plan), never a hard failure.
        }
        return true;
    }

    private static boolean backtrackEditorial(LayoutRequest request, SearchState state,
                                              List<WorkItem> queue, int qi,
                                              Map<String, Integer> sequenceById,
                                              long[] backtracksLeft) {
        if (qi == queue.size()) {
            return true;
        }
        state.tick();
        WorkItem item = queue.get(qi);

        if (item.type() == com.metrodaily.layout.model.ItemType.ADVERTISEMENT) {
            AdSpec center = request.ads().stream()
                    .filter(ad -> ad.centerSpread() && ad.id().equals(item.itemId()))
                    .findFirst().orElseThrow();
            if (!state.canPlaceCenterSpread(center)) {
                return false;
            }
            List<Placement> ps = state.placeCenterSpread(center);
            if (backtrackEditorial(request, state, queue, qi + 1, sequenceById, backtracksLeft)) {
                return true;
            }
            state.removeCenterSpread(center, ps);
            return false;
        }

        List<SearchState.Candidate> candidates = state.editorialCandidates(item, sequenceById);
        int limit = Math.min(candidates.size(), MAX_CANDIDATES_PER_ITEM);
        for (int ci = 0; ci < limit; ci++) {
            SearchState.Candidate candidate = candidates.get(ci);
            if (!candidate.split()) {
                Placement placed = state.placeFragment(item, candidate.page(), item.size(),
                        item.continuation() ? 1 : 0);
                if (backtrackEditorial(request, state, queue, qi + 1, sequenceById, backtracksLeft)) {
                    return true;
                }
                state.removeEditorialPlacement(placed);
            } else {
                int headSize = item.size() - candidate.splitRemainder();
                Placement head = state.placeFragment(item, candidate.page(), headSize, 0);
                queue.add(qi + 1, WorkItem.continuation(
                        item.itemId(), candidate.splitRemainder(), item.color(), candidate.page()));
                if (backtrackEditorial(request, state, queue, qi + 1, sequenceById, backtracksLeft)) {
                    return true;
                }
                queue.remove(qi + 1);
                state.removeEditorialPlacement(head);
            }
            if (--backtracksLeft[0] <= 0) {
                return false;
            }
        }
        return false;
    }
}
