package com.metrodaily.layout.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A single page: its placements, used capacity and whether it is printed in colour. */
public final class Page {
    private final int pageNumber;
    private final int capacity;
    private final List<Placement> placements = new ArrayList<>();
    private int used;
    private boolean color;

    public Page(int pageNumber, int capacity) {
        this.pageNumber = pageNumber;
        this.capacity = capacity;
    }

    public int pageNumber() {
        return pageNumber;
    }

    public int capacity() {
        return capacity;
    }

    public int used() {
        return used;
    }

    public int remaining() {
        return capacity - used;
    }

    public boolean color() {
        return color;
    }

    public List<Placement> placements() {
        return Collections.unmodifiableList(placements);
    }

    public void add(Placement p) {
        if (p.size() > remaining()) {
            throw new IllegalStateException("page " + pageNumber + " overflow");
        }
        placements.add(p);
        used += p.size();
        color |= p.color();
    }

    /** Force the colour flag, e.g. when a mate page enables colour for the whole pair. */
    public void markColor() {
        this.color = true;
    }

    public void remove(Placement p) {
        if (!placements.remove(p)) {
            throw new IllegalStateException("placement not found on page " + pageNumber);
        }
        used -= p.size();
        color = placements.stream().anyMatch(Placement::color);
    }
}
