package com.ccfb.press.engine;

import com.ccfb.press.model.Ad;
import com.ccfb.press.model.Article;
import com.ccfb.press.model.ContentItem;
import com.ccfb.press.model.Edition;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 输入校验:在搜索之前排除"任何方案都不可能合法"的数据问题。
 * 注意:某版数下装不下属于搜索问题(会继续加版),不在此列。
 */
public final class EditionValidator {

    public List<String> validate(Edition edition) {
        List<String> errors = new ArrayList<>();
        if (edition == null) {
            return List.of("edition 为空");
        }
        int cap = edition.getPageCapacity();
        if (cap < 10) {
            errors.add("单版容量 pageCapacity 过小(>=10),实际=" + cap);
        }

        Set<String> ids = new HashSet<>();
        for (ContentItem item : edition.allItems()) {
            if (!ids.add(item.getId())) {
                errors.add("素材 id 重复: " + item.getId());
            }
            if (item.getArea() <= 0) {
                errors.add("素材[" + item.getId() + "]面积非法: " + item.getArea());
            }
            if (item instanceof Article article) {
                if (!article.isContinuable() && item.getArea() > cap) {
                    errors.add("短稿[" + item.getId() + "]面积 " + item.getArea()
                            + " 超过单版容量 " + cap + " 且不允许转版");
                }
                if (article.isContinuable() && item.getArea() > 2 * cap) {
                    errors.add("长稿[" + item.getId() + "]面积 " + item.getArea()
                            + " 超过两版容量 " + (2 * cap) + "(只能转一次,最多两个块)");
                }
            } else if (item instanceof Ad ad && ad.isCenterSpread()) {
                if (item.getArea() > 2 * cap) {
                    errors.add("中心跨版广告[" + item.getId() + "]面积 " + item.getArea()
                            + " 超过跨版容量 " + (2 * cap));
                }
            } else {
                if (item.getArea() > cap) {
                    errors.add("素材[" + item.getId() + "](" + item.kind()
                            + ")面积 " + item.getArea() + " 超过单版容量 " + cap);
                }
            }
        }

        // 中心跨版广告若有多条,面积之和不应超过中心两版总容量(搜索也会判不可行,这里给明确错误)
        int centerArea = edition.getAds().stream()
                .filter(Ad::isCenterSpread)
                .mapToInt(Ad::getArea).sum();
        if (centerArea > 2 * cap) {
            errors.add("中心跨版广告总面积 " + centerArea + " 超过最中间两版容量 " + (2 * cap));
        }
        return errors;
    }

    public void requireValid(Edition edition) {
        List<String> errors = validate(edition);
        if (!errors.isEmpty()) {
            throw new LayoutInputException("版面输入不合法:\n  - " + String.join("\n  - ", errors));
        }
    }
}
