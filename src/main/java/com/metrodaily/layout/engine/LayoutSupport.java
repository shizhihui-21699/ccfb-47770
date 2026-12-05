package com.metrodaily.layout.engine;

import com.metrodaily.layout.model.AdSpec;
import com.metrodaily.layout.model.Article;
import com.metrodaily.layout.model.ImageItem;
import com.metrodaily.layout.model.InvalidRequestException;
import com.metrodaily.layout.model.LayoutPlan;
import com.metrodaily.layout.model.LayoutRequest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Shared helpers: request validation, lower bounds, queue ordering and result verification. */
final class LayoutSupport {

    private LayoutSupport() {
    }

    static void validate(LayoutRequest request) {
        Set<String> ids = new HashSet<>();
        for (Article a : request.articles()) {
            if (!ids.add(a.id())) {
                throw new InvalidRequestException("duplicate article id: " + a.id());
            }
        }
        for (ImageItem i : request.images()) {
            if (!ids.add(i.id())) {
                throw new InvalidRequestException("duplicate image id: " + i.id());
            }
            if (i.articleId() != null
                    && request.articles().stream().noneMatch(a -> a.id().equals(i.articleId()))) {
                throw new InvalidRequestException(
                        "image " + i.id() + " links unknown article " + i.articleId());
            }
        }
        for (AdSpec ad : request.ads()) {
            if (!ids.add(ad.id())) {
                throw new InvalidRequestException("duplicate ad id: " + ad.id());
            }
        }
        long centerCount = request.ads().stream().filter(AdSpec::centerSpread).count();
        if (centerCount > 1) {
            throw new InvalidRequestException(
                    "at most one centre-spread ad can occupy the middle pages; found " + centerCount);
        }
        int cap = request.pageCapacity();
        for (Article a : request.articles()) {
            if (!a.jumpable() && a.size() > cap) {
                throw new InvalidRequestException("non-jumpable article " + a.id()
                        + " size " + a.size() + " exceeds page capacity " + cap);
            }
        }
        for (ImageItem i : request.images()) {
            if (i.size() > cap) {
                throw new InvalidRequestException("image " + i.id()
                        + " size " + i.size() + " exceeds page capacity " + cap);
            }
        }
        for (AdSpec ad : request.ads()) {
            int perPage = ad.centerSpread() ? Math.max(ad.size(), ad.rightSize()) : ad.size();
            if (perPage > cap) {
                throw new InvalidRequestException("ad " + ad.id()
                        + " per-page size " + perPage + " exceeds page capacity " + cap);
            }
        }
        int requiredColorPairs = requiredColorPairs(request);
        if (requiredColorPairs > request.press().colorPairCapacity()) {
            throw new InvalidRequestException(
                    "colour demand needs at least " + requiredColorPairs + " colour pairs but press has "
                            + request.press().colorPairCapacity());
        }
    }

    /** Distinct colour pairs that colour-demanding content could need (dense packing best case). */
    static int requiredColorPairs(LayoutRequest request) {
        int colorUnits = 0;
        for (Article a : request.articles()) {
            if (a.color() == com.metrodaily.layout.model.ColorRequirement.COLOR_REQUIRED) {
                colorUnits += a.size();
            }
        }
        for (ImageItem i : request.images()) {
            if (i.color() == com.metrodaily.layout.model.ColorRequirement.COLOR_REQUIRED) {
                colorUnits += i.size();
            }
        }
        for (AdSpec ad : request.ads()) {
            if (ad.color() == com.metrodaily.layout.model.ColorRequirement.COLOR_REQUIRED) {
                colorUnits += ad.totalSize();
            }
        }
        int perPair = request.pageCapacity() * 2;
        return (colorUnits + perPair - 1) / perPair;
    }

    /**
     * Smallest multiple-of-4 page count covering mandatory volume: articles, images and the
     * centre-spread ad (bound to the middle pages). Normal ads are droppable, so they never
     * inflate the minimum page count; they compete for whatever space remains.
     */
    static int lowerBoundPages(LayoutRequest request) {
        long volume = request.articles().stream().mapToLong(Article::size).sum()
                + request.images().stream().mapToLong(ImageItem::size).sum()
                + request.ads().stream().filter(AdSpec::centerSpread)
                        .mapToLong(AdSpec::totalSize).sum();
        int byVolume = (int) ((volume + request.pageCapacity() - 1) / request.pageCapacity());
        int bound = Math.max(byVolume, request.press().minPages());
        return bound % 4 == 0 ? bound : (bound / 4 + 1) * 4;
    }

    /**
     * Editorial work order: centre-spread ad first (it fixes the middle pages early),
     * then articles by sequence (long jumpable first inside a tie), then linked images,
     * then standalone images.
     */
    static List<WorkItem> editorialQueue(LayoutRequest request) {
        List<WorkItem> queue = new ArrayList<>();
        request.ads().stream().filter(AdSpec::centerSpread).findFirst().ifPresent(ad ->
                queue.add(WorkItem.centerAd(ad.id(), ad.totalSize(), ad.color())));

        List<Article> articles = new ArrayList<>(request.articles());
        articles.sort(Comparator.comparingInt(Article::sequence)
                .thenComparing(Comparator.comparingInt(Article::size).reversed())
                .thenComparing(Article::id));
        for (Article a : articles) {
            queue.add(WorkItem.article(a.id(), a.size(), a.color(), a.jumpable(), a.sequence()));
        }
        for (ImageItem image : request.images()) {
            queue.add(WorkItem.image(image.id(), image.size(), image.color(), image.articleId()));
        }
        return queue;
    }

    /** Ads for the ad phase: centre spread first, then value-dense, high value first. */
    static List<AdSpec> normalAdsByValue(LayoutRequest request) {
        return request.ads().stream()
                .filter(ad -> !ad.centerSpread())
                .sorted(Comparator.comparingInt(AdSpec::value).reversed()
                        .thenComparingInt(AdSpec::size)
                        .thenComparing(AdSpec::id))
                .toList();
    }

    static List<AdSpec> centerFirst(List<AdSpec> ads) {
        List<AdSpec> out = new ArrayList<>();
        ads.stream().filter(AdSpec::centerSpread).forEach(out::add);
        out.addAll(normalAdsFrom(ads));
        return out;
    }

    private static List<AdSpec> normalAdsFrom(List<AdSpec> ads) {
        return ads.stream()
                .filter(ad -> !ad.centerSpread())
                .sorted(Comparator.comparingInt(AdSpec::value).reversed()
                        .thenComparingInt(AdSpec::size)
                        .thenComparing(AdSpec::id))
                .toList();
    }

    static void assertValid(LayoutPlan plan, LayoutRequest request) {
        List<String> violations = LayoutValidator.validate(
                plan,
                request.articles(),
                request.images(),
                request.ads(),
                request.press(),
                request.pageCapacity());
        if (!violations.isEmpty()) {
            throw new IllegalStateException("internal error: generated plan violates constraints: "
                    + String.join("; ", violations));
        }
    }
}
