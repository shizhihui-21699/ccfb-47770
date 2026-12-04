package com.ccfb.press.press;

/**
 * 对开纸拼版几何(本服务的"版式取舍"之一,在 README 中有完整说明)。
 *
 * <p>约定:总版数 N=4k,版号按阅读顺序 1..N。每 4 版对应一张对开纸(一帖),
 * 纸内按对折拼版的经典 4 页 imposition 排布:
 * <pre>
 *   纸的外侧(外页):  左 = 4s+4(第4版)   右 = 4s+1(第1版)
 *   纸的内侧(内页):  左 = 4s+2(第2版)   右 = 4s+3(第3版)
 * </pre>
 * 同一面的两个版共用该纸的套色位,构成一对"对应版":
 * 外侧对 (4s+1 ↔ 4s+4),内侧对 (4s+2 ↔ 4s+3)。
 * 规则"一个版要彩,其对应版跟着变彩"即按此对传播。
 *
 * <p>全报最中间两版固定为 {@code N/2} 与 {@code N/2+1},是中心跨版广告的唯一合法位置
 * (业务规则直接指定;在 k 为奇数时它们恰好是中间帖的内侧对,如 N=12 时为 6↔7)。
 */
public final class Imposition {

    private Imposition() {
    }

    public static int roundUpToMultipleOfFour(int n) {
        if (n <= 0) {
            return 4;
        }
        return ((n + 3) / 4) * 4;
    }

    public static boolean isMultipleOfFour(int n) {
        return n > 0 && n % 4 == 0;
    }

    public static int sheetCount(int pageCount) {
        if (!isMultipleOfFour(pageCount)) {
            throw new IllegalArgumentException("总版数必须是 4 的倍数: " + pageCount);
        }
        return pageCount / 4;
    }

    /** 中心跨版左版(1-based)。 */
    public static int centerLeft(int pageCount) {
        return pageCount / 2;
    }

    /** 中心跨版右版(1-based)。 */
    public static int centerRight(int pageCount) {
        return pageCount / 2 + 1;
    }

    public static boolean isCenterPage(int pageCount, int page) {
        return page == centerLeft(pageCount) || page == centerRight(pageCount);
    }

    /**
     * 套色对的稳定编号(从 0 开始):每张纸两对,
     * key = sheetIndex*2 + side(side=0 外侧对,side=1 内侧对)。
     */
    public static int pairKey(int pageOneBased) {
        int p = pageOneBased - 1;
        int sheet = p / 4;
        int r = p % 4;
        int side = (r == 1 || r == 2) ? 1 : 0;
        return sheet * 2 + side;
    }

    /** 人类可读的套色对标识,如 "S2-内"。 */
    public static String pairId(int pageOneBased) {
        int p = pageOneBased - 1;
        int sheet = p / 4;
        int r = p % 4;
        String side = (r == 1 || r == 2) ? "内" : "外";
        return "S" + (sheet + 1) + "-" + side;
    }

    /** 同套色位的对应版版号(1-based)。 */
    public static int mate(int pageOneBased) {
        int p = pageOneBased - 1;
        int r = p % 4;
        int base = p - r;
        int mateR;
        switch (r) {
            case 0: mateR = 3; break; // 外侧对: 第1版 <-> 第4版
            case 3: mateR = 0; break;
            case 1: mateR = 2; break; // 内侧对: 第2版 <-> 第3版
            default: mateR = 1; break;
        }
        return base + mateR + 1;
    }

    /**
     * 全部套色对,每对返回 {@code int[]{a,b}} 两个 1-based 版号,按纸序、外/内顺序。
     */
    public static java.util.List<int[]> pairPages(int pageCount) {
        int sheets = sheetCount(pageCount);
        java.util.List<int[]> pairs = new java.util.ArrayList<>(sheets * 2);
        for (int s = 0; s < sheets; s++) {
            int first = 4 * s + 1;
            pairs.add(new int[]{first, first + 3});       // 外侧对 (1,4) 形态
            pairs.add(new int[]{first + 1, first + 2});  // 内侧对 (2,3) 形态
        }
        return pairs;
    }

    public static int ceilDiv(int numerator, int denominator) {
        if (denominator <= 0) {
            throw new IllegalArgumentException("denominator must be positive");
        }
        return (numerator + denominator - 1) / denominator;
    }
}
