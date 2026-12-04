package com.ccfb.press.samples;

import com.ccfb.press.model.Ad;
import com.ccfb.press.model.Article;
import com.ccfb.press.model.Edition;
import com.ccfb.press.model.LayoutConfig;
import com.ccfb.press.model.Photo;

import java.util.List;

/**
 * 当晚夜班样例:2026-12-05 都市报夜班编辑部录入的一期真实感数据。
 * 与 {@code samples/sample-edition.json} 内容保持一致(SelfTest 中有漂移检查)。
 *
 * <p>数据刻意覆盖全部难点:
 * <ul>
 *   <li>总面积 848 单位 → 面积下界 9 版 → 向上取 4 的倍数 = 12 版(最小总版数);</li>
 *   <li>1 条 180 单位的彩色中心跨版汽车广告 → 锁定 P6+P7;</li>
 *   <li>两组竞品(可乐 2 条、乳品 2 条)→ 相邻/同版互斥,且彩色竞品可借套色对聚类;</li>
 *   <li>1 篇 150 单位长稿 → 必须且只能后转一次;</li>
 *   <li>6 张图片(3 彩 3 黑白)与 10 条已售广告(6 彩)。</li>
 * </ul>
 */
public final class SampleEditions {

    private SampleEditions() {
    }

    public static Edition nightEdition() {
        List<Article> articles = List.of(
                new Article("A01", "我市今夜迎入冬首场降雪 市政部门连夜除雪", 42, false),
                new Article("A02", "地铁新线今晚通车 末班车延时至零点", 36, false),
                new Article("A03", "深度调查:夜经济里的点灯人——深夜食堂的十二个小时", 150, true),
                new Article("A04", "同城德比战报:补时绝杀 主队三比二", 28, false),
                new Article("A05", "跨年演唱会阵容公布 三地联动直播", 24, false),
                new Article("A06", "十一月夜市消费数据发布 同比增长两成", 20, false),
                new Article("A07", "深夜公交调整三条路线 覆盖产业园", 18, false),
                new Article("A08", "社论:把温暖送到夜班路上", 16, false));

        List<Photo> photos = List.of(
                new Photo("P01", "头版雪景大图:火车站前的雪夜", 30, true),
                new Photo("P02", "跨年演唱会舞台效果图", 18, true),
                new Photo("P03", "地铁新线站台实景", 16, false),
                new Photo("P04", "德比补时进球瞬间", 14, false),
                new Photo("P05", "夜市美食街灯火", 12, true),
                new Photo("P06", "深夜公交站牌", 10, false));

        List<Ad> ads = List.of(
                new Ad("AD-COKE", "可口可乐 冬日暖瓶促销", 40, true, "可口可乐", "cola", false),
                new Ad("AD-PEPSI", "百事可乐 跨年狂欢季", 36, true, "百事可乐", "cola", false),
                new Ad("AD-MENGNIU", "蒙牛 每晚一杯温奶", 30, true, "蒙牛", "dairy", false),
                new Ad("AD-YILI", "伊利 纯牛奶品质升级", 28, true, "伊利", "dairy", false),
                new Ad("AD-AUTO", "星驰全新SUV 中心跨版震撼上市", 180, true, "星驰汽车", null, true),
                new Ad("AD-HDL", "海底捞 深夜营业到凌晨", 22, false, "海底捞", null, false),
                new Ad("AD-JD", "京东 双十二好物节", 24, true, "京东", null, false),
                new Ad("AD-MT", "美团 外卖夜宵不打烊", 18, false, "美团", null, false),
                new Ad("AD-LJ", "链家 年末置业指南", 16, false, "链家", null, false),
                new Ad("AD-CM", "中国移动 5G 畅聊套餐", 20, true, "中国移动", null, false));

        return new Edition("ed-20261205-night", "2026-12-05", 100,
                articles, photos, ads, new LayoutConfig(2_000L, 120_000, 96));
    }
}
