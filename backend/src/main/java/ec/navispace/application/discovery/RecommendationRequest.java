package ec.navispace.application.discovery;

/**
 * Validated input of CU08, shaped after `RecommendationRequest` in the OpenAPI: a query of 1 to
 * {@value #MAX_QUERY_LENGTH} characters and a limit of 1 to {@value #MAX_LIMIT} (10 by default).
 *
 * <p>The query is the only thing that may ever be sent to an external assistant, so its size is
 * bounded here, before any adapter sees it.
 */
public record RecommendationRequest(String query, int limit) {
    public static final int MAX_QUERY_LENGTH = 200;
    public static final int DEFAULT_LIMIT = 10;
    public static final int MAX_LIMIT = Recommendation.MAX_ITEMS;

    public RecommendationRequest {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("The query is required.");
        }
        query = query.strip();
        if (query.length() > MAX_QUERY_LENGTH) {
            throw new IllegalArgumentException("The query has at most " + MAX_QUERY_LENGTH + " characters.");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("The limit must be between 1 and " + MAX_LIMIT + ".");
        }
    }

    /** A missing limit means the default, as in the contract. */
    public static RecommendationRequest of(String query, Integer limit) {
        return new RecommendationRequest(query, limit == null ? DEFAULT_LIMIT : limit);
    }
}
