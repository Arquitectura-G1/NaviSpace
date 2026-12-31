package ec.navispace.application.discovery;

/** How a CU08 answer was produced. The names are the values of `RecommendationResult.mode` in the OpenAPI. */
public enum RecommendationMode {
    /** The assistant interpreted the need and every result was checked against the catalog. */
    AI_ASSISTED,
    /** Conventional search answered, either because the assistant failed or was not used. */
    CONVENTIONAL
}
