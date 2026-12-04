package com.ccfb.press.engine;

import com.ccfb.press.model.Ad;
import com.ccfb.press.model.Edition;
import com.ccfb.press.model.LayoutPlan;
import com.ccfb.press.press.Imposition;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 版面分配服务的统一入口(也是未来 HTTP/消息接口背后的领域服务)。
 *
 * <p>核心流程:
 * <ol>
 *   <li>校验输入数据;</li>
 *   <li>计算总版数的严格下界:面积容量下界 + 竞品分离下界,并向上取到 4 的倍数
 *       (任何合法方案的总版数都必须是 4 的倍数且不小于该下界);</li>
 *   <li>从下界开始按 +4 递增,对每个 N 运行 {@link PlacementSearch};
 *       第一个找到可行方案的 N 即全局最小总版数——这就是"开印时限内总版数最少"的保证;</li>
 *   <li>对最终方案再跑独立约束复验,任何违例都视为服务缺陷抛出。</li>
 * </ol>
 * 次级目标(彩版最省、已售广告版位最优)在固定 N 的搜索内以字典序优化完成。
 */
public final class LayoutService {

    private final EditionValidator inputValidator = new EditionValidator();
    private final ConstraintValidator planValidator = new ConstraintValidator();

    public LayoutPlan plan(Edition edition) {
        inputValidator.requireValid(edition);

        int cap = edition.getPageCapacity();
        int areaLowerBound = Imposition.ceilDiv(edition.totalArea(), cap);

        Map<String, Integer> rivalGroupSize = new HashMap<>();
        for (Ad ad : edition.getAds()) {
            if (ad.getCompetitorGroup() != null) {
                rivalGroupSize.merge(ad.getCompetitorGroup(), 1, Integer::sum);
            }
        }
        // 同组 g 条竞品两两不能同版/相邻:在 N 个版的路径上至少需要 2g-1 个版。
        int rivalLowerBound = 1;
        for (int g : rivalGroupSize.values()) {
            rivalLowerBound = Math.max(rivalLowerBound, 2 * g - 1);
        }

        int rawLowerBound = Math.max(4, Math.max(areaLowerBound, rivalLowerBound));
        int firstN = Imposition.roundUpToMultipleOfFour(rawLowerBound);
        int upperBound = computeUpperBound(edition, rivalGroupSize, firstN);

        SearchOutcome last = null;
        for (int n = firstN; n <= upperBound; n += 4) {
            SearchOutcome outcome = new PlacementSearch(edition, n).run();
            last = outcome;
            if (outcome.feasible() && outcome.plan() != null) {
                LayoutPlan plan = outcome.plan();
                List<Violation> violations = planValidator.validate(edition, plan);
                if (!violations.isEmpty()) {
                    // 搜索候选已按约束过滤;走到这里说明装配/校验逻辑有 bug,宁可失败也不出错版。
                    throw new IllegalStateException("求解结果未通过约束复验:\n  " + violations);
                }
                return plan;
            }
        }

        String diag = last == null ? "未尝试任何版数"
                : ("最后尝试 N=" + last.pageCount()
                + ", nodes=" + last.nodes()
                + ", budgetLimited=" + last.budgetLimited()
                + ", exhaustive=" + last.exhaustive()
                + ", mode=" + last.mode());
        throw new LayoutInputException("在最小候选 " + firstN + " 到上限 " + upperBound
                + " 版之间未找到可行排版。" + diag
                + "。请检查素材面积/竞品组数/中心跨版广告是否超出印刷能力。");
    }

    /**
     * 宽松上界(仅用于终止搜索):面积 + 余量、竞品分离 + 余量、默认 24 版起,
     * 并受配置 maxPages 限制。真实最小 N 几乎总是落在下界附近。
     */
    private int computeUpperBound(Edition edition, Map<String, Integer> rivalGroupSize, int firstN) {
        int cap = edition.getPageCapacity();
        int areaPages = Imposition.ceilDiv(edition.totalArea(), cap);
        int rivalPages = 0;
        for (int g : rivalGroupSize.values()) {
            rivalPages = Math.max(rivalPages, 2 * g + 8);
        }
        int raw = Math.max(firstN, Math.max(areaPages + 8, Math.max(rivalPages, 24)));
        int rounded = Imposition.roundUpToMultipleOfFour(raw);
        return Math.min(edition.getConfig().getMaxPages(), rounded);
    }
}
