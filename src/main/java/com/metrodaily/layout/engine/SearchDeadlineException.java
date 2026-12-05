package com.metrodaily.layout.engine;

/** Signals that the press-time search budget ran out while the search stack is deep. */
public class SearchDeadlineException extends RuntimeException {
    public SearchDeadlineException() {
        super("search deadline reached");
    }
}
