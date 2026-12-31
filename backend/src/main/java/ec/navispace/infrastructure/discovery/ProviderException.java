package ec.navispace.infrastructure.discovery;

import java.util.Objects;

/**
 * A failure while talking to the provider. The message is fixed per kind and never repeats what the
 * provider said or any credential; the cause is kept for internal logs only.
 */
public final class ProviderException extends RuntimeException {
    public enum Kind { UNAVAILABLE, TIMEOUT }

    private final Kind kind;

    public ProviderException(Kind kind) {
        this(kind, null);
    }

    public ProviderException(Kind kind, Throwable cause) {
        super(Objects.requireNonNull(kind) == Kind.TIMEOUT
                ? "The provider did not answer in time." : "The provider is not available.", cause);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
