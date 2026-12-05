package com.metrodaily.layout.engine;

/** Node budget exhausted; reported to callers like a timeout. */
public class NodeBudgetException extends RuntimeException {
    public NodeBudgetException() {
        super("search node budget exhausted");
    }
}
