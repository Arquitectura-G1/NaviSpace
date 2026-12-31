package ec.navispace.infrastructure.discovery;

import ec.navispace.application.discovery.AssistantFailure;
import ec.navispace.application.discovery.AssistantPort;
import ec.navispace.application.discovery.AssistantProposal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Anti-corruption layer between an external AI provider and the core of Discovery (DDD-035). It
 * implements the core's {@link AssistantPort} over an {@link AssistantClient} and turns the
 * provider's untrusted answer into an {@link AssistantProposal}.
 *
 * <p>Entries that cannot be used are dropped one by one, so a mostly good answer still helps. An
 * answer with nothing usable left is reported as an invalid response. No provider type, text or
 * identifier crosses this class.
 */
public final class ExternalAssistant implements AssistantPort {
    public static final int MAX_KEYWORDS = 10;
    public static final int MAX_DESTINATIONS = 20;
    public static final int MAX_KEYWORD_LENGTH = 200;

    private static final Logger LOG = LoggerFactory.getLogger(ExternalAssistant.class);

    private final AssistantClient client;

    public ExternalAssistant(AssistantClient client) {
        this.client = Objects.requireNonNull(client);
    }

    @Override
    public AssistantProposal propose(String need) {
        ProviderAnswer answer;
        try {
            answer = client.ask(need);
        } catch (ProviderException failure) {
            // Only the kind is logged: never the provider's text, a stack trace or a credential.
            LOG.warn("Assistant provider failed ({})", failure.kind());
            throw new AssistantFailure(reason(failure.kind()), failure);
        } catch (RuntimeException unexpected) {
            LOG.error("Assistant client failed unexpectedly ({})", unexpected.getClass().getSimpleName());
            throw new AssistantFailure(AssistantFailure.Reason.UNAVAILABLE, unexpected);
        }
        return translate(answer);
    }

    private static AssistantFailure.Reason reason(ProviderException.Kind kind) {
        return switch (kind) {
            case TIMEOUT -> AssistantFailure.Reason.TIMEOUT;
            case UNAVAILABLE -> AssistantFailure.Reason.UNAVAILABLE;
        };
    }

    private static AssistantProposal translate(ProviderAnswer answer) {
        if (answer == null) {
            throw new AssistantFailure(AssistantFailure.Reason.INVALID_RESPONSE);
        }
        List<String> keywords = keywords(answer.keywords());
        List<UUID> destinations = destinations(answer.destinations());
        AssistantProposal proposal = new AssistantProposal(keywords, destinations);
        if (proposal.isEmpty()) {
            throw new AssistantFailure(AssistantFailure.Reason.INVALID_RESPONSE);
        }
        return proposal;
    }

    /** Trimmed, non-blank, not too long and without repeats ignoring case. The first ones win. */
    private static List<String> keywords(List<String> raw) {
        if (raw == null) return List.of();
        Map<String, String> unique = new LinkedHashMap<>();
        for (String value : raw) {
            if (value == null) continue;
            String keyword = value.strip();
            if (keyword.isEmpty() || keyword.length() > MAX_KEYWORD_LENGTH) continue;
            unique.putIfAbsent(keyword.toLowerCase(Locale.ROOT), keyword);
            if (unique.size() == MAX_KEYWORDS) break;
        }
        return new ArrayList<>(unique.values());
    }

    /** Only identifiers in the canonical UUID form count. Anything else is not a catalog id. */
    private static List<UUID> destinations(List<String> raw) {
        if (raw == null) return List.of();
        Set<UUID> unique = new LinkedHashSet<>();
        for (String value : raw) {
            UUID id = canonicalUuid(value);
            if (id != null) unique.add(id);
            if (unique.size() == MAX_DESTINATIONS) break;
        }
        return new ArrayList<>(unique);
    }

    private static UUID canonicalUuid(String value) {
        if (value == null) return null;
        String text = value.strip();
        try {
            UUID id = UUID.fromString(text);
            // UUID.fromString accepts shortened forms such as "1-1-1-1-1". Those are not real ids.
            return id.toString().equalsIgnoreCase(text) ? id : null;
        } catch (IllegalArgumentException notAnId) {
            return null;
        }
    }
}
