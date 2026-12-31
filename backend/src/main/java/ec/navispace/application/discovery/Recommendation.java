package ec.navispace.application.discovery;

import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import java.util.List;
import java.util.Objects;

/**
 * Answer of CU08, shaped after `RecommendationResult` in the OpenAPI. The constructor enforces the
 * contract so an inconsistent answer cannot exist: an assisted answer has no fallback reason, a
 * conventional one always says why, and there are at most {@value #MAX_ITEMS} items.
 */
public record Recommendation(RecommendationMode mode, FallbackReason fallbackReason,
                             List<SearchItem> items, List<Object> promotions) {
    public static final int MAX_ITEMS = 20;

    public Recommendation {
        Objects.requireNonNull(mode);
        items = List.copyOf(Objects.requireNonNull(items));
        promotions = List.copyOf(Objects.requireNonNull(promotions));
        if (mode == RecommendationMode.AI_ASSISTED && fallbackReason != null) {
            throw new IllegalArgumentException("An assisted recommendation has no fallback reason.");
        }
        if (mode == RecommendationMode.CONVENTIONAL && fallbackReason == null) {
            throw new IllegalArgumentException("A conventional recommendation must state its fallback reason.");
        }
        if (items.size() > MAX_ITEMS) {
            throw new IllegalArgumentException("A recommendation has at most " + MAX_ITEMS + " items.");
        }
    }

    /** Promotions stay empty: no offer is invented, and recommendations are never mixed with them. */
    public static Recommendation assisted(List<SearchItem> items) {
        return new Recommendation(RecommendationMode.AI_ASSISTED, null, items, List.of());
    }

    public static Recommendation conventional(FallbackReason reason, List<SearchItem> items) {
        return new Recommendation(RecommendationMode.CONVENTIONAL, Objects.requireNonNull(reason), items, List.of());
    }
}
