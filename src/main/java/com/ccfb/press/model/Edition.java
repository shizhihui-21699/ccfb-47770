package com.ccfb.press.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 一个夜班当晚录入的完整版面需求:稿件 + 图片 + 已售广告 + 版面/求解参数。
 * 所有列表在构造时做防御性拷贝,服务层拿到的输入不可变。
 */
public final class Edition {

    private final String id;
    private final String date;
    /** 单版容量(版面单位)。 */
    private final int pageCapacity;
    private final List<Article> articles;
    private final List<Photo> photos;
    private final List<Ad> ads;
    private final LayoutConfig config;

    public Edition(String id, String date, int pageCapacity,
                   List<Article> articles, List<Photo> photos, List<Ad> ads,
                   LayoutConfig config) {
        this.id = id == null ? "edition" : id;
        this.date = date == null ? "" : date;
        this.pageCapacity = pageCapacity > 0 ? pageCapacity : 100;
        this.articles = List.copyOf(articles == null ? List.of() : articles);
        this.photos = List.copyOf(photos == null ? List.of() : photos);
        this.ads = List.copyOf(ads == null ? List.of() : ads);
        this.config = config == null ? new LayoutConfig() : config;
    }

    public String getId() { return id; }
    public String getDate() { return date; }
    public int getPageCapacity() { return pageCapacity; }
    public List<Article> getArticles() { return articles; }
    public List<Photo> getPhotos() { return photos; }
    public List<Ad> getAds() { return ads; }
    public LayoutConfig getConfig() { return config; }

    /** 全部素材(稿件、图片、广告)。 */
    public List<ContentItem> allItems() {
        List<ContentItem> all = new ArrayList<>(articles.size() + photos.size() + ads.size());
        all.addAll(articles);
        all.addAll(photos);
        all.addAll(ads);
        return all;
    }

    /** 全部素材面积之和(中心跨版广告按跨两版的完整面积计)。 */
    public int totalArea() {
        int sum = 0;
        for (ContentItem item : allItems()) {
            sum += item.getArea();
        }
        return sum;
    }
}
