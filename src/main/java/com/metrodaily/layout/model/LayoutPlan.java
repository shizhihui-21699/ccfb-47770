package com.metrodaily.layout.model;

import java.util.List;

/**
 * The final layout for one edition.
 *
 * @param pageCount           total pages, always a multiple of 4
 * @param colorPairsEnabled   sheet-sides switched to colour (each holds 2 pages)
 * @param colorPairsNeeded    sheet-sides that carry at least one colour-demanding placement
 * @param colorWastedPages    colour-printed pages carrying no colour-demanding content
 * @param adValuePlaced       total value of sold ads that made the edition
 * @param totalAdValue        value of every sold ad in the request
 * @param jumpCount           number of articles continued onto a later page
 * @param droppedAdIds        ads that could not be placed
 */
public record LayoutPlan(
        int pageCount,
        List<Page> pages,
        List<Sheet> sheets,
        int colorPairsEnabled,
        int colorPairsNeeded,
        int colorWastedPages,
        int adValuePlaced,
        int totalAdValue,
        int jumpCount,
        List<String> droppedAdIds
) {
    public LayoutPlan {
        pages = List.copyOf(pages);
        sheets = List.copyOf(sheets);
        droppedAdIds = List.copyOf(droppedAdIds);
    }
}
