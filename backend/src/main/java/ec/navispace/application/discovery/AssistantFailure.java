package ec.navispace.application.discovery;

import java.util.Objects;

/**
 * The only failure an {@link AssistantPort} may report. The message is fixed per reason: it never
 * carries the provider's answer, its error text or any credential. The cause stays available for
 * internal logs only.
 */
public final class AssistantFailure extends RuntimeException {
    public enum Reason { UNAVAILABLE, TIMEOUT, INVALID_RESPONSE }

    private final Reason reason;

    public AssistantFailure(Reason reason) {
        this(reason, null);
    }

    public AssistantFailure(Reason reason, Throwable cause) {
        super(message(Objects.requireNonNull(reason)), cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    private static String message(Reason reason) {
        return switch (reason) {
            case UNAVAILABLE -> "The assistant is not available.";
            case TIMEOUT -> "The assistant did not answer in time.";
            case INVALID_RESPONSE -> "The assistant answer cannot be used.";
        };
    }
}
