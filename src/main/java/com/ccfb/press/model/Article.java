package com.ccfb.press.model;

/**
 * 稿件。
 *
 * <p>{@code continuable=true} 表示长稿,允许"转版":正文可拆成起版块与续版块,
 * 续版只能落在更靠后的版,且全稿最多转一次(即最多两个块)。短稿必须整块落在一个版上。
 */
public final class Article extends ContentItem {

    /** 是否为可转版长稿。 */
    private final boolean continuable;

    public Article(String id, String title, int area, boolean continuable) {
        super(id, title, area, false);
        this.continuable = continuable;
    }

    @Override
    public String kind() { return "ARTICLE"; }

    public boolean isContinuable() { return continuable; }
}
