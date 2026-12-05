package com.metrodaily.layout.model;

import java.util.List;

/**
 * One physical sheet of folded broadsheet, carrying four pages.
 * Pages are printed on two sheet-sides; each side is one colour pair:
 * colour is always enabled for both pages of a side together.
 */
public record Sheet(
        int sheetIndex,
        List<Integer> outerPages,
        List<Integer> innerPages,
        boolean outerColor,
        boolean innerColor
) {
    public Sheet {
        outerPages = List.copyOf(outerPages);
        innerPages = List.copyOf(innerPages);
    }
}
