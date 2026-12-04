package com.ccfb.press.model;

/**
 * 求解器运行参数。
 *
 * <p>夜班场景的硬要求是"开印时限内出方案",所以搜索带节点数与墙钟时间双预算:
 * 预算内尽量枚举更优方案(彩版更省、广告版位更好),预算用尽时返回已找到的最优可行方案。
 */
public final class LayoutConfig {

    /** 单次版数候选的搜索墙钟预算(毫秒)。 */
    private final long timeBudgetMs;
    /** 单次版数候选的 DFS 节点预算。 */
    private final int nodeBudget;
    /** 版数搜索的硬上限(四的倍数)。 */
    private final int maxPages;

    public LayoutConfig() {
        this(2_000L, 120_000, 96);
    }

    public LayoutConfig(long timeBudgetMs, int nodeBudget, int maxPages) {
        if (timeBudgetMs <= 0 || nodeBudget <= 0 || maxPages < 4) {
            throw new IllegalArgumentException("非法的 LayoutConfig: " + timeBudgetMs + "," + nodeBudget + "," + maxPages);
        }
        this.timeBudgetMs = timeBudgetMs;
        this.nodeBudget = nodeBudget;
        this.maxPages = maxPages;
    }

    public long getTimeBudgetMs() { return timeBudgetMs; }
    public int getNodeBudget() { return nodeBudget; }
    public int getMaxPages() { return maxPages; }
}
