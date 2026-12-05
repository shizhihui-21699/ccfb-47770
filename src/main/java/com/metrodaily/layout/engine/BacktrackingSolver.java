package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.AdSpec;
import com.metrodaily.layout.model.LayoutPlan;
import com.metrodaily.layout.model.LayoutRequest;
import com.metrodaily.layout.model.Placement;
import com.metrodaily.layout.model.SolveResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Branch-and-bound allocator for one fixed page count.
 *
 * <p>Two phases:</p>
 * <ol>
 *   <li>editorial DFS (articles, images, the mandatory centre spread) with candidate-page
 *       branching, jump splits and a per-node candidate cap to keep the tree press-time small;</li>
 *   <li>advertisement DFS over normal ads in value order with a drop option per ad, pruned by the
 *       lexicographic incumbent and an upper-bound on remaining value.</li>
 * </ol>
 *
 * <p>Objective at fixed N, minimised lexicographically:
 * (-placed ad value, colour waste pages, colour pairs enabled, jump count).</p>
 *
 * <p>Tradeoff decision: sold ads are committed revenue, so maximising their value outranks
 * colour-waste savings; the forced colour of a mate page is press physics, not discretionary
 * waste. Colour waste and pair count are still optimised among layouts of equal ad value.</p>
 */
public final class BacktrackingSolver implements LayoutSolver {

    /** Lexicographic objective tuple; smaller is better. */
    public record Objective(int negativeAdValue, int waste, int enabledPairs, int jumps)
            implements Comparable<Objective> {
        @Override
        public int compareTo(Objective o) {
            int c = Integer.compare(negativeAdValue, o.negativeAdValue);
            if (c != 0) {
                return c;
            }
            c = Integer.compare(waste, o.waste);
            if (c != 0) {
                return c;
            }
            c = Integer.compare(enabledPairs, o.enabledPairs);
            if (c != 0) {
                return c;
            }
            return Integer.compare(jumps, o.jumps);
        }
    }

    private static final int CANDIDATE_CAP = 10;

    private final long nodeBudget;
    private long nodesUsed;

    public BacktrackingSolver(long nodeBudget) {
        this.nodeBudget = nodeBudget;
    }

    public BacktrackingSolver() {
        // The wall-clock deadline is the real press-time guard; this cap stops pathological trees
        // from burning the whole budget on one page count, leaving room to try the next count.
        this(300_000L);
    }

    @Override
    public String name() {
        return "branch-and-bound";
    }

    @Override
    public SolveResult solve(LayoutRequest request) {
        long start = System.nanoTime();
        LayoutSupport.validate(request);
        nodesUsed = 0;
        boolean truncated = false;
        int totalAdValue = request.ads().stream().mapToInt(AdSpec::value).sum();
        Map<String, Integer> sequenceById = new HashMap<>();
        request.articles().forEach(a -> sequenceById.put(a.id(), a.sequence()));
        List<AdSpec> normalAds = LayoutSupport.normalAdsByValue(request);
        int[] suffixValue = suffixValues(normalAds);

        SearchState bestState = null;
        Incumbent bestIncumbent = null;
        int bestN = -1;

        for (int n = LayoutSupport.lowerBoundPages(request);
             n <= request.press().maxPages();
             n += 4) {
            // Greedy seeds an incumbent for this N so pruning is effective from the first branch.
            SearchState seed = new SearchState(n, request.pageCapacity(),
                    request.press(), start + request.deadlineNanos());
            seed.setTotalAdValue(totalAdValue);
            boolean greedyOk = GreedySolver.greedyFixedN(request, seed);

            SearchState state = new SearchState(n, request.pageCapacity(),
                    request.press(), start + request.deadlineNanos());
            state.setTotalAdValue(totalAdValue);
            Incumbent incumbent = new Incumbent();
            if (greedyOk) {
                incumbent.keepIfBetter(objectiveOf(seed), seed.snapshot());
            }
            List<WorkItem> queue = LayoutSupport.editorialQueue(request);
            try {
                editorialDfs(request, state, queue, 0, sequenceById, normalAds,
                        suffixValue, incumbent);
            } catch (SearchDeadlineException | NodeBudgetException e) {
                truncated = true;
            }
            if (incumbent.snapshot != null) {
                // Page count dominates every fixed-N objective: the first feasible N is the winner.
                bestState = state;
                bestIncumbent = incumbent;
                bestN = n;
                break;
            }
        }

        if (bestState == null) {
            return new SolveResult(null, SolveResult.Status.INFEASIBLE,
                    System.nanoTime() - start, nodesUsed,
                    "no feasible page count inside press limits");
        }
        bestState.restore(bestIncumbent.snapshot);
        final SearchState restored = bestState;
        List<String> dropped = request.ads().stream().map(AdSpec::id)
                .filter(id -> !restored.hasPlacement(id))
                .toList();
        LayoutPlan plan = bestState.toPlan(dropped);
        LayoutSupport.assertValid(plan, request);
        SolveResult.Status status = truncated || bestIncumbent.truncated
                ? SolveResult.Status.BEST_EFFORT
                : SolveResult.Status.OPTIMAL;
        return new SolveResult(plan, status, System.nanoTime() - start,
                bestState.nodes() + nodesUsed,
                status == SolveResult.Status.OPTIMAL
                        ? "optimal at minimum feasible page count " + bestN
                        : "best effort at page count " + bestN + " (budget/deadline bound)");
    }

    private static int[] suffixValues(List<AdSpec> ads) {
        int[] suffix = new int[ads.size() + 1];
        for (int i = ads.size() - 1; i >= 0; i--) {
            suffix[i] = suffix[i + 1] + ads.get(i).value();
        }
        return suffix;
    }

    private static Objective objectiveOf(SearchState state) {
        return new Objective(-state.adValuePlaced(), state.colorWastedPages(),
                state.enabledPairs(), state.jumpCount());
    }

    private void budgetTick(SearchState state) {
        state.tick();
        nodesUsed++;
        if (nodesUsed > nodeBudget) {
            throw new NodeBudgetException();
        }
    }

    // ------------------------------------------------------------------
    // Phase 1: editorial content
    // ------------------------------------------------------------------

    private void editorialDfs(LayoutRequest request, SearchState state, List<WorkItem> queue,
                              int qi, Map<String, Integer> sequenceById,
                              List<AdSpec> normalAds, int[] suffixValue,
                              Incumbent incumbent) {
        budgetTick(state);
        if (qi == queue.size()) {
            adDfs(request, state, normalAds, 0, suffixValue, incumbent);
            return;
        }
        WorkItem item = queue.get(qi);

        if (item.type() == com.metrodaily.layout.model.ItemType.ADVERTISEMENT) {
            AdSpec center = request.ads().stream()
                    .filter(ad -> ad.centerSpread() && ad.id().equals(item.itemId()))
                    .findFirst().orElseThrow();
            if (!state.canPlaceCenterSpread(center)) {
                return; // mandatory centre spread cannot fit: this branch is infeasible
            }
            List<Placement> ps = state.placeCenterSpread(center);
            editorialDfs(request, state, queue, qi + 1, sequenceById, normalAds, suffixValue, incumbent);
            state.removeCenterSpread(center, ps);
            return;
        }

        List<SearchState.Candidate> candidates = state.editorialCandidates(item, sequenceById);
        if (candidates.isEmpty()) {
            return;
        }
        boolean capped = candidates.size() > CANDIDATE_CAP;
        if (capped) {
            candidates = new ArrayList<>(candidates.subList(0, CANDIDATE_CAP));
            incumbent.truncated = true;
        }
        for (SearchState.Candidate candidate : candidates) {
            if (!candidate.split()) {
                Placement placed = state.placeFragment(item, candidate.page(), item.size(),
                        item.continuation() ? 1 : 0);
                editorialDfs(request, state, queue, qi + 1, sequenceById, normalAds,
                        suffixValue, incumbent);
                state.removeEditorialPlacement(placed);
            } else {
                int headSize = item.size() - candidate.splitRemainder();
                Placement head = state.placeFragment(item, candidate.page(), headSize, 0);
                queue.add(qi + 1, WorkItem.continuation(
                        item.itemId(), candidate.splitRemainder(), item.color(), candidate.page()));
                editorialDfs(request, state, queue, qi + 1, sequenceById, normalAds,
                        suffixValue, incumbent);
                queue.remove(qi + 1);
                state.removeEditorialPlacement(head);
            }
        }
    }

    // ------------------------------------------------------------------
    // Phase 2: droppable normal ads, value maximised under the incumbent
    // ------------------------------------------------------------------

    private void adDfs(LayoutRequest request, SearchState state, List<AdSpec> ads,
                       int ai, int[] suffixValue, Incumbent incumbent) {
        budgetTick(state);
        if (ai == ads.size()) {
            incumbent.keepIfBetter(objectiveOf(state), state.snapshot());
            return;
        }
        AdSpec ad = ads.get(ai);

        // Upper-bound prune: even placing every remaining ad cannot beat the incumbent value.
        if (incumbent.snapshot != null) {
            int bestPossibleValue = state.adValuePlaced() + suffixValue[ai];
            Objective bestPossible = new Objective(
                    -bestPossibleValue, state.colorWastedPages(),
                    state.enabledPairs(), state.jumpCount());
            if (incumbent.objective.compareTo(bestPossible) < 0) {
                return;
            }
        }

        List<Integer> pages = state.adCandidates(ad);
        for (int page : pages) {
            Placement placed = state.placeAd(ad, page);
            adDfs(request, state, ads, ai + 1, suffixValue, incumbent);
            state.removeAdPlacement(placed, ad);
        }
        // Drop branch: unsold-for-tonight ads are allowed, reported in the final plan.
        adDfs(request, state, ads, ai + 1, suffixValue, incumbent);
    }

    /** Best objective and the state snapshot that achieves it. */
    private static final class Incumbent {
        private Objective objective;
        private SearchState.Snapshot snapshot;
        private boolean truncated;

        void keepIfBetter(Objective candidate, SearchState.Snapshot snap) {
            if (objective == null || candidate.compareTo(objective) < 0) {
                objective = candidate;
                snapshot = snap;
            }
        }
    }
}
