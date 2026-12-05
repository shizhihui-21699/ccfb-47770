package com.metrodaily.layout.service;

import com.metrodaily.layout.engine.BacktrackingSolver;
import com.metrodaily.layout.engine.GreedySolver;
import com.metrodaily.layout.engine.LayoutSolver;
import com.metrodaily.layout.model.LayoutRequest;
import com.metrodaily.layout.model.SolveResult;

/**
 * Entry point used by the night-desk application.
 * Defaults to branch-and-bound; the greedy solver remains available as a fast fallback.
 */
public final class LayoutService {

    private final LayoutSolver solver;

    public LayoutService() {
        this(new BacktrackingSolver());
    }

    public LayoutService(LayoutSolver solver) {
        this.solver = solver;
    }

    public static LayoutService greedy() {
        return new LayoutService(new GreedySolver());
    }

    public SolveResult allocate(LayoutRequest request) {
        return solver.solve(request);
    }

    public String solverName() {
        return solver.name();
    }
}
