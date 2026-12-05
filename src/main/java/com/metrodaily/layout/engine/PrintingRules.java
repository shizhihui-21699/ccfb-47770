package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.Sheet;

import java.util.ArrayList;
import java.util.List;

/**
 * Imposition arithmetic for a broadsheet folded from whole sheets.
 *
 * <p>Every sheet carries four pages. With zero-based page numbering, page {@code p} is always
 * printed opposite its mate {@code N-1-p}; the two pages of a sheet-side form one colour pair.
 * Colour is therefore enabled and consumed in pairs: making one page colour makes its mate colour
 * too, which is exactly the press rule "one page goes colour, its counterpart goes colour".</p>
 */
public final class PrintingRules {

    private PrintingRules() {
    }

    public static boolean isValidPageCount(int n) {
        return n > 0 && n % 4 == 0;
    }

    public static int sheetCount(int pageCount) {
        if (!isValidPageCount(pageCount)) {
            throw new IllegalArgumentException("page count must be a positive multiple of 4: " + pageCount);
        }
        return pageCount / 4;
    }

    /** The page printed on the same sheet-side as {@code page}. */
    public static int matePage(int page, int pageCount) {
        return pageCount - 1 - page;
    }

    /** Stable index of the colour pair (sheet-side) containing {@code page}. */
    public static int pairIndex(int page, int pageCount) {
        return Math.min(page, matePage(page, pageCount));
    }

    /** Both pages of the pair containing {@code page}, in ascending order. */
    public static int[] pairPages(int page, int pageCount) {
        int a = pairIndex(page, pageCount);
        return new int[]{a, matePage(a, pageCount)};
    }

    /** Number of distinct colour pairs (sheet-sides) in an edition: two per sheet. */
    public static int pairCount(int pageCount) {
        return pageCount / 2;
    }

    /**
     * Two pages are adjacent as a reader turns pages: consecutive page numbers.
     * (The two centre pages are consecutive and therefore adjacent.)
     */
    public static boolean adjacent(int a, int b) {
        return Math.abs(a - b) == 1;
    }

    /** The two middle pages; they are mates on one sheet and each other's neighbour. */
    public static int[] centerPages(int pageCount) {
        int left = pageCount / 2 - 1;
        return new int[]{left, left + 1};
    }

    /** Reconstruct every physical sheet from the page-level colour flags. */
    public static List<Sheet> buildSheets(int pageCount, boolean[] pageColor) {
        if (pageColor.length != pageCount) {
            throw new IllegalArgumentException("pageColor length mismatch");
        }
        List<Sheet> sheets = new ArrayList<>();
        int sheetsN = sheetCount(pageCount);
        for (int s = 0; s < sheetsN; s++) {
            int outerLow = s;
            int outerHigh = pageCount - 1 - s;
            int innerLow = pageCount / 2 - 1 - s;
            int innerHigh = pageCount / 2 + s;
            sheets.add(new Sheet(
                    s,
                    List.of(outerLow, outerHigh),
                    List.of(innerLow, innerHigh),
                    pageColor[outerLow] || pageColor[outerHigh],
                    pageColor[innerLow] || pageColor[innerHigh]
            ));
        }
        return sheets;
    }
}
