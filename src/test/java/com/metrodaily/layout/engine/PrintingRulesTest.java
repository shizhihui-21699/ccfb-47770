package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.AdSpec;
import com.metrodaily.layout.model.ColorRequirement;
import com.metrodaily.layout.model.LayoutPlan;
import com.metrodaily.layout.model.Placement;
import com.metrodaily.layout.model.PressSpec;
import com.metrodaily.layout.model.Sheet;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrintingRulesTest {

    @Test
    void matesAreSymmetricAndSumToLastPage() {
        int n = 16;
        for (int p = 0; p < n; p++) {
            int mate = PrintingRules.matePage(p, n);
            assertEquals(p + mate, n - 1);
            assertEquals(p, PrintingRules.matePage(mate, n));
        }
        assertEquals(7, PrintingRules.matePage(8, n));
    }

    @Test
    void centerPagesAreMatesAndNeighbours() {
        int[] center = PrintingRules.centerPages(8);
        assertEquals(3, center[0]);
        assertEquals(4, center[1]);
        assertEquals(center[1], PrintingRules.matePage(center[0], 8));
        assertTrue(PrintingRules.adjacent(center[0], center[1]));
    }

    @Test
    void sheetReconstructionMatchesManualImposition() {
        // 8 pages, 2 sheets:
        // sheet0 outer (0,7), inner (3,4); sheet1 outer (1,6), inner (2,5)
        boolean[] color = {true, true, false, false, false, false, true, true};
        List<Sheet> sheets = PrintingRules.buildSheets(8, color);
        assertEquals(2, sheets.size());
        assertEquals(List.of(0, 7), sheets.get(0).outerPages());
        assertEquals(List.of(3, 4), sheets.get(0).innerPages());
        assertEquals(List.of(1, 6), sheets.get(1).outerPages());
        assertEquals(List.of(2, 5), sheets.get(1).innerPages());
        assertTrue(sheets.get(0).outerColor());
        assertFalse(sheets.get(1).innerColor());
    }

    @Test
    void onlyMultiplesOfFourAreValidEditions() {
        assertFalse(PrintingRules.isValidPageCount(6));
        assertTrue(PrintingRules.isValidPageCount(8));
    }
}
