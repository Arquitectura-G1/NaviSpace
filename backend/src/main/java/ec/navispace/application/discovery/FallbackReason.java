package ec.navispace.application.discovery;

import java.util.Objects;

/**
 * Generic reason why conventional search replaced the assistant. The names are the values of
 * `RecommendationResult.fallbackReason` in the OpenAPI. They say what happened without revealing the
 * provider's answer or credentials.
 */
public enum FallbackReason {
    AI_UNAVAILABLE,
    AI_TIMEOUT,
    AI_INVALID_RESPONSE;

    public static FallbackReason from(AssistantFailure.Reason reason) {
        return switch (Objects.requireNonNull(reason)) {
            case UNAVAILABLE -> AI_UNAVAILABLE;
            case TIMEOUT -> AI_TIMEOUT;
            case INVALID_RESPONSE -> AI_INVALID_RESPONSE;
        };
    }
}
