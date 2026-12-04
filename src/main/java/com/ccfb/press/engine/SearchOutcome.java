package com.ccfb.press.engine;

import com.ccfb.press.model.LayoutPlan;

/**
 * 固定版数搜索的结果。
 *
 * @param pageCount        搜索的总版数 N(4 的倍数)
 * @param feasible        是否找到可行方案
 * @param plan            最优方案(预算内最优叶,或首个叶,或贪心兜底)
 * @param nodes           DFS 节点数
 * @param budgetLimited   是否触发节点/时间预算(此时"未找到"不代表无解)
 * @param elapsedMs       搜索耗时
 * @param mode            DFS / GREEDY_FALLBACK
 * @param exhaustive      DFS 是否完整遍历完(未触预算);true 且 feasible=false 可判定该 N 无解
 */
public record SearchOutcome(
        int pageCount,
        boolean feasible,
        LayoutPlan plan,
        int nodes,
        boolean budgetLimited,
        long elapsedMs,
        String mode,
        boolean exhaustive) {
}
