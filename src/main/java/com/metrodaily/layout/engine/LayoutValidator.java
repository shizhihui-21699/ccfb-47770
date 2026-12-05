package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.AdSpec;
import com.metrodaily.layout.model.Article;
import com.metrodaily.layout.model.ImageItem;
import com.metrodaily.layout.model.ItemType;
import com.metrodaily.layout.model.LayoutPlan;
import com.metrodaily.layout.model.Placement;
import com.metrodaily.layout.model.Page;
import com.metrodaily.layout.model.PressSpec;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Single source of truth for every hard press/editorial constraint.
 * The search only emits layouts that pass these checks, and the test suite re-checks every result.
 */
public final class LayoutValidator {

    private LayoutValidator() {
    }

    public static List<String> validate(LayoutPlan plan,
                                        List<Article> articles,
                                        List<ImageItem> images,
                                        List<AdSpec> ads,
                                        PressSpec press,
                                        int pageCapacity) {
        List<String> violations = new ArrayList<>();
        int n = plan.pageCount();

        if (!PrintingRules.isValidPageCount(n)) {
            violations.add("page count " + n + " is not a positive multiple of 4");
        }
        if (n < press.minPages() || n > press.maxPages()) {
            violations.add("page count " + n + " outside press range ["
                    + press.minPages() + ", " + press.maxPages() + "]");
        }
        if (plan.pages().size() != n) {
            violations.add("plan declares " + n + " pages but contains " + plan.pages().size());
        }

        // ---- per-page capacity and colour bookkeeping
        boolean[] pageColor = new boolean[n];
        for (Page page : plan.pages()) {
            int p = page.pageNumber();
            if (p < 0 || p >= n) {
                violations.add("page number out of range: " + p);
                continue;
            }
            if (page.used() > pageCapacity) {
                violations.add("page " + p + " overflows: " + page.used() + " > " + pageCapacity);
            }
            pageColor[p] = page.color();
        }

        // ---- colour pairs: a colour page forces its mate colour, and pair count fits the press
        if (n > 0) {
            for (int p = 0; p < n; p++) {
                if (pageColor[p] && !pageColor[PrintingRules.matePage(p, n)]) {
                    violations.add("page " + p + " is colour but mate page "
                            + PrintingRules.matePage(p, n) + " is not");
                }
            }
            long enabledPairs = plan.sheets().stream()
                    .flatMap(s -> java.util.stream.Stream.of(s.outerColor(), s.innerColor()))
                    .filter(Boolean::booleanValue).count();
            if (enabledPairs > press.colorPairCapacity()) {
                violations.add("colour pairs enabled (" + enabledPairs
                        + ") exceed press capacity (" + press.colorPairCapacity() + ")");
            }
        }

        Map<String, List<Placement>> byItem = indexPlacements(plan);

        checkArticles(articles, byItem, violations);
        checkImages(images, articles, byItem, pageColor, violations);
        checkAds(ads, n, byItem, pageColor, violations);
        checkCompetitorSeparation(ads, byItem, violations);
        checkArticleOrder(articles, byItem, violations);
        return violations;
    }

    private static Map<String, List<Placement>> indexPlacements(LayoutPlan plan) {
        Map<String, List<Placement>> byItem = new HashMap<>();
        for (Page page : plan.pages()) {
            for (Placement placement : page.placements()) {
                byItem.computeIfAbsent(placement.itemId(), k -> new ArrayList<>()).add(placement);
            }
        }
        return byItem;
    }

    private static void checkArticles(List<Article> articles,
                                      Map<String, List<Placement>> byItem,
                                      List<String> violations) {
        for (Article article : articles) {
            List<Placement> ps = byItem.get(article.id());
            if (ps == null || ps.isEmpty()) {
                violations.add("article not placed: " + article.id());
                continue;
            }
            if (ps.size() > 2) {
                violations.add("article " + article.id() + " split into " + ps.size() + " parts (max 2)");
            }
            int placed = ps.stream().mapToInt(Placement::size).sum();
            if (placed != article.size()) {
                violations.add("article " + article.id() + " placed size " + placed
                        + " != declared " + article.size());
            }
            boolean allArticleType = ps.stream().allMatch(p -> p.type() == ItemType.ARTICLE);
            if (!allArticleType) {
                violations.add("article " + article.id() + " has non-article placements");
            }
            if (ps.size() == 2) {
                if (!article.jumpable()) {
                    violations.add("non-jumpable article was continued: " + article.id());
                }
                Placement head = ps.stream().filter(p -> p.partIndex() == 0).findFirst().orElse(null);
                Placement tail = ps.stream().filter(p -> p.partIndex() == 1).findFirst().orElse(null);
                if (head == null || tail == null) {
                    violations.add("article " + article.id() + " jump parts must be indexed 0 and 1");
                } else if (tail.page() <= head.page()) {
                    violations.add("article " + article.id()
                            + " continuation must go strictly forward to a later page");
                }
            }
        }
    }

    private static void checkImages(List<ImageItem> images,
                                    List<Article> articles,
                                    Map<String, List<Placement>> byItem,
                                    boolean[] pageColor,
                                    List<String> violations) {
        Map<String, Article> articleById = new HashMap<>();
        articles.forEach(a -> articleById.put(a.id(), a));
        for (ImageItem image : images) {
            List<Placement> ps = byItem.get(image.id());
            if (ps == null || ps.isEmpty()) {
                violations.add("image not placed: " + image.id());
                continue;
            }
            if (ps.size() != 1) {
                violations.add("image " + image.id() + " must occupy exactly one page");
                continue;
            }
            Placement p = ps.get(0);
            if (p.type() != ItemType.IMAGE || p.size() != image.size()) {
                violations.add("image " + image.id() + " placement metadata mismatch");
            }
            if (image.color().name().equals("COLOR_REQUIRED") && !pageColor[p.page()]) {
                violations.add("colour image " + image.id() + " placed on black-only page " + p.page());
            }
            if (image.articleId() != null) {
                Article linked = articleById.get(image.articleId());
                if (linked == null) {
                    violations.add("image " + image.id() + " links unknown article " + image.articleId());
                } else {
                    List<Placement> articlePs = byItem.get(linked.id());
                    if (articlePs != null) {
                        int firstPage = articlePs.stream().mapToInt(Placement::page).min().orElseThrow();
                        if (p.page() < firstPage) {
                            violations.add("image " + image.id() + " lands before its article "
                                    + linked.id());
                        }
                    }
                }
            }
        }
    }

    private static void checkAds(List<AdSpec> ads,
                                 int n,
                                 Map<String, List<Placement>> byItem,
                                 boolean[] pageColor,
                                 List<String> violations) {
        int[] center = PrintingRules.centerPages(n);
        for (AdSpec ad : ads) {
            List<Placement> ps = byItem.get(ad.id());
            if (ps == null) {
                continue; // dropped ad: allowed, reported separately
            }
            if (ps.stream().anyMatch(p -> p.type() != ItemType.ADVERTISEMENT)) {
                violations.add("ad " + ad.id() + " has non-ad placements");
            }
            if (ad.centerSpread()) {
                if (ps.size() != 2) {
                    violations.add("centre-spread ad " + ad.id() + " needs 2 placements, got " + ps.size());
                    continue;
                }
                List<Integer> pages = ps.stream().map(Placement::page).sorted().toList();
                if (pages.get(0) != center[0] || pages.get(1) != center[1]) {
                    violations.add("centre-spread ad " + ad.id() + " not on centre pages "
                            + center[0] + "/" + center[1]);
                }
                int left = ps.stream().filter(p -> p.page() == center[0]).mapToInt(Placement::size).sum();
                int right = ps.stream().filter(p -> p.page() == center[1]).mapToInt(Placement::size).sum();
                if (left != ad.size() || right != ad.rightSize()) {
                    violations.add("centre-spread ad " + ad.id() + " size mismatch");
                }
            } else {
                if (ps.size() != 1) {
                    violations.add("single-page ad " + ad.id() + " has " + ps.size() + " placements");
                    continue;
                }
                if (ps.get(0).size() != ad.size()) {
                    violations.add("ad " + ad.id() + " size mismatch");
                }
            }
            if (ad.color().name().equals("COLOR_REQUIRED")) {
                for (Placement p : ps) {
                    if (!pageColor[p.page()]) {
                        violations.add("colour ad " + ad.id() + " on black-only page " + p.page());
                    }
                }
            }
        }
    }

    private static void checkCompetitorSeparation(List<AdSpec> ads,
                                                  Map<String, List<Placement>> byItem,
                                                  List<String> violations) {
        Map<String, List<AdSpec>> byGroup = new HashMap<>();
        for (AdSpec ad : ads) {
            if (ad.competitorGroup() != null) {
                byGroup.computeIfAbsent(ad.competitorGroup(), k -> new ArrayList<>()).add(ad);
            }
        }
        for (Map.Entry<String, List<AdSpec>> entry : byGroup.entrySet()) {
            List<AdSpec> group = entry.getValue();
            for (int i = 0; i < group.size(); i++) {
                for (int j = i + 1; j < group.size(); j++) {
                    List<Placement> a = byItem.get(group.get(i).id());
                    List<Placement> b = byItem.get(group.get(j).id());
                    if (a == null || b == null) {
                        continue;
                    }
                    for (Placement pa : a) {
                        for (Placement pb : b) {
                            if (pa.page() == pb.page() || PrintingRules.adjacent(pa.page(), pb.page())) {
                                violations.add("competitor ads " + group.get(i).id() + " and "
                                        + group.get(j).id() + " conflict on/near page " + pa.page());
                            }
                        }
                    }
                }
            }
        }
    }

    private static void checkArticleOrder(List<Article> articles,
                                          Map<String, List<Placement>> byItem,
                                          List<String> violations) {
        List<Article> ordered = articles.stream()
                .sorted(java.util.Comparator.comparingInt(Article::sequence))
                .toList();
        for (int i = 0; i < ordered.size(); i++) {
            for (int j = i + 1; j < ordered.size(); j++) {
                Article a = ordered.get(i);
                Article b = ordered.get(j);
                if (a.sequence() == b.sequence()) {
                    continue;
                }
                List<Placement> pa = byItem.get(a.id());
                List<Placement> pb = byItem.get(b.id());
                if (pa == null || pb == null) {
                    continue;
                }
                int firstA = pa.stream().mapToInt(Placement::page).min().orElseThrow();
                int firstB = pb.stream().mapToInt(Placement::page).min().orElseThrow();
                if (firstA > firstB) {
                    violations.add("article order violated: " + a.id() + " (seq " + a.sequence()
                            + ") starts after " + b.id() + " (seq " + b.sequence() + ")");
                }
            }
        }
    }
}
