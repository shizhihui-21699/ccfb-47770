package com.ccfb.press.model;

import java.util.List;

/**
 * 一个版的最终版面:版号、所属套色对、对应版、是否彩色,以及本版上的全部落版块。
 */
public final class PageLayout {

    private final int pageNumber;
    /** 套色对标识,如 "S2-内"(第 2 张纸内侧对)。 */
    private final String pairId;
    /** 同一张纸同一套色位上的对应版版号。 */
    private final int matePage;
    /** 本版是否为彩色版(套色对被任一彩色内容激活后,对中两版均为彩)。 */
    private final boolean color;
    private final List<Block> blocks;
    private final int usedArea;

    public PageLayout(int pageNumber, String pairId, int matePage, boolean color,
                      List<Block> blocks, int usedArea) {
        this.pageNumber = pageNumber;
        this.pairId = pairId;
        this.matePage = matePage;
        this.color = color;
        this.blocks = List.copyOf(blocks);
        this.usedArea = usedArea;
    }

    public int getPageNumber() { return pageNumber; }
    public String getPairId() { return pairId; }
    public int getMatePage() { return matePage; }
    public boolean isColor() { return color; }
    public List<Block> getBlocks() { return blocks; }
    public int getUsedArea() { return usedArea; }

    public int freeArea(int pageCapacity) {
        return pageCapacity - usedArea;
    }
}
