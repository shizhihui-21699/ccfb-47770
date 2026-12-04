package com.ccfb.press.model;

import java.util.List;

/**
 * 一次完整的版面分配方案:总版数、逐版布局、每个素材的落版决策与指标。
 * 方案由 {@code PlanAssembler} 根据搜索决策装配,并可被 {@code ConstraintValidator} 复验。
 */
public final class LayoutPlan {

    private final Edition edition;
    private final int pageCount;
    private final List<PageLayout> pages;
    private final List<Placement> placements;
    private final PlanMetrics metrics;
    private final List<String> notes;

    public LayoutPlan(Edition edition, int pageCount, List<PageLayout> pages,
                      List<Placement> placements, PlanMetrics metrics, List<String> notes) {
        this.edition = edition;
        this.pageCount = pageCount;
        this.pages = List.copyOf(pages);
        this.placements = List.copyOf(placements);
        this.metrics = metrics;
        this.notes = notes == null ? List.of() : List.copyOf(notes);
    }

    public Edition getEdition() { return edition; }
    public String getEditionId() { return edition == null ? null : edition.getId(); }
    public String getDate() { return edition == null ? null : edition.getDate(); }
    public int getPageCapacity() { return edition == null ? 100 : edition.getPageCapacity(); }
    public int getPageCount() { return pageCount; }
    public List<PageLayout> getPages() { return pages; }
    public List<Placement> getPlacements() { return placements; }
    public PlanMetrics getMetrics() { return metrics; }
    public List<String> getNotes() { return notes; }

    /** 1-based 取版。 */
    public PageLayout page(int pageNumber) {
        if (pageNumber < 1 || pageNumber > pages.size()) {
            throw new IndexOutOfBoundsException("版号越界: " + pageNumber + ", 总版数=" + pages.size());
        }
        return pages.get(pageNumber - 1);
    }

    public Placement placementOf(String itemId) {
        for (Placement p : placements) {
            if (p.getItemId().equals(itemId)) {
                return p;
            }
        }
        return null;
    }
}
