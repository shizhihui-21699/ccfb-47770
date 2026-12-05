package com.metrodaily.layout.model;

/**
 * Outcome of a solver run. {@code plan} is null only when no feasible edition exists
 * within the press limits (for example colour demand exceeds the press colour capacity).
 */
public record SolveResult(
        LayoutPlan plan,
        Status status,
        long elapsedNanos,
        long nodesVisited,
        String message
) {
    public enum Status {
        /** Search finished with a proof that the returned plan is optimal for the lexicographic objective. */
        OPTIMAL,
        /** A feasible plan was returned but the deadline / node budget stopped further improvement. */
        BEST_EFFORT,
        /** No feasible layout exists inside the press limits. */
        INFEASIBLE
    }

    public boolean isFeasible() {
        return plan != null;
    }
}
