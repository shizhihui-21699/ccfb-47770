package com.ccfb.press.model;

/**
 * 方案的量化指标,既是优化目标的比较依据,也是给夜班编辑的复盘数据。
 *
 * <p>优化优先级(与需求一致,字典序):
 * <ol>
 *   <li>总版数最少(由外层按 4 的倍数递增搜索保证);</li>
 *   <li>彩版最省:先最小化 {@link #colorPages}(被激活的套色对数量决定彩版数=2×彩对),
 *       再最小化 {@link #wastedColorPages}(彩版上没有任何彩色内容、纯被对应版带彩的"浪费彩版");</li>
 *   <li>已售广告价值最大:{@link #adQualityScore} 按广告面积×版位权重累计;
 *       所有已售广告合同必登,{@link #adCount}/{@link #soldAdArea} 应与输入一致。</li>
 * </ol>
 */
public final class PlanMetrics {

    private final int pageCount;
    private final int sheetCount;
    private final int colorPairs;
    private final int colorPages;
    private final int wastedColorPages;
    private final int colorItemCount;
    private final int colorItemArea;
    private final int adCount;
    private final int soldAdArea;
    private final int centerAdCount;
    private final int jumpedArticleCount;
    private final int emptyPages;
    private final long loadSquareSum;
    private final int totalArea;
    private final int totalCapacity;
    private final long adQualityScore;
    private final long elapsedMs;
    private final int searchNodes;
    private final String searchMode;

    public PlanMetrics(int pageCount, int sheetCount, int colorPairs, int colorPages,
                       int wastedColorPages, int colorItemCount, int colorItemArea,
                       int adCount, int soldAdArea, int centerAdCount,
                       int jumpedArticleCount, int emptyPages, long loadSquareSum,
                       int totalArea, int totalCapacity,
                       long adQualityScore, long elapsedMs, int searchNodes, String searchMode) {
        this.pageCount = pageCount;
        this.sheetCount = sheetCount;
        this.colorPairs = colorPairs;
        this.colorPages = colorPages;
        this.wastedColorPages = wastedColorPages;
        this.colorItemCount = colorItemCount;
        this.colorItemArea = colorItemArea;
        this.adCount = adCount;
        this.soldAdArea = soldAdArea;
        this.centerAdCount = centerAdCount;
        this.jumpedArticleCount = jumpedArticleCount;
        this.emptyPages = emptyPages;
        this.loadSquareSum = loadSquareSum;
        this.totalArea = totalArea;
        this.totalCapacity = totalCapacity;
        this.adQualityScore = adQualityScore;
        this.elapsedMs = elapsedMs;
        this.searchNodes = searchNodes;
        this.searchMode = searchMode;
    }

    public double utilization() {
        return totalCapacity == 0 ? 0.0 : (double) totalArea / totalCapacity;
    }

    public int getPageCount() { return pageCount; }
    public int getSheetCount() { return sheetCount; }
    public int getColorPairs() { return colorPairs; }
    public int getColorPages() { return colorPages; }
    public int getWastedColorPages() { return wastedColorPages; }
    public int getColorItemCount() { return colorItemCount; }
    public int getColorItemArea() { return colorItemArea; }
    public int getAdCount() { return adCount; }
    public int getSoldAdArea() { return soldAdArea; }
    public int getCenterAdCount() { return centerAdCount; }
    public int getJumpedArticleCount() { return jumpedArticleCount; }
    /** 完全没有内容的空版数(均衡目标要消除整版空白)。 */
    public int getEmptyPages() { return emptyPages; }
    /** 各版已用面积平方和:总面积固定时越小表示版间负载越均衡。 */
    public long getLoadSquareSum() { return loadSquareSum; }
    public int getTotalArea() { return totalArea; }
    public int getTotalCapacity() { return totalCapacity; }
    public long getAdQualityScore() { return adQualityScore; }
    public long getElapsedMs() { return elapsedMs; }
    public int getSearchNodes() { return searchNodes; }
    public String getSearchMode() { return searchMode; }
}
