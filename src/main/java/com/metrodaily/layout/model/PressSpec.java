package com.metrodaily.layout.model;

/**
 * Physical press limits.
 *
 * @param minSheets          minimum sheets the press run supports (each sheet = 4 pages)
 * @param maxSheets          maximum sheets the press can fold in one run
 * @param colorPairCapacity  maximum number of sheet-sides (colour pairs = 2 pages) with colour units
 */
public record PressSpec(int minSheets, int maxSheets, int colorPairCapacity) {

    public PressSpec {
        if (minSheets < 1) {
            throw new IllegalArgumentException("minSheets must be >= 1");
        }
        if (maxSheets < minSheets) {
            throw new IllegalArgumentException("maxSheets must be >= minSheets");
        }
        if (colorPairCapacity < 0) {
            throw new IllegalArgumentException("colorPairCapacity must be >= 0");
        }
    }

    public int maxPages() {
        return maxSheets * 4;
    }

    public int minPages() {
        return minSheets * 4;
    }
}
