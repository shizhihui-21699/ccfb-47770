package com.ccfb.press.model;

/**
 * 图片。{@code color=true} 为彩色图片,会强制其所在版的套色对变彩。
 * 图片是不可拆分的整块素材。
 */
public final class Photo extends ContentItem {

    public Photo(String id, String title, int area, boolean color) {
        super(id, title, area, color);
    }

    @Override
    public String kind() { return "PHOTO"; }
}
