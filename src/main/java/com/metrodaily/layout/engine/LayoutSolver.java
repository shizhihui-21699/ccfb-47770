package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.LayoutRequest;
import com.metrodaily.layout.model.SolveResult;

/** A page-allocation strategy. Implementations must be deterministic and honor the request deadline. */
public interface LayoutSolver {

    String name();

    SolveResult solve(LayoutRequest request);
}
