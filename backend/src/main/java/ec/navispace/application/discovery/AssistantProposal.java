package ec.navispace.application.discovery;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * What the assistant understood from a need: search terms and, optionally, destinations it
 * suggests. Both are only proposals. A suggested id may not exist in the catalog.
 */
public record AssistantProposal(List<String> keywords, List<UUID> destinationIds) {
    public AssistantProposal {
        keywords = List.copyOf(Objects.requireNonNull(keywords));
        destinationIds = List.copyOf(Objects.requireNonNull(destinationIds));
        for (String keyword : keywords) {
            if (keyword.isBlank()) {
                throw new IllegalArgumentException("A keyword cannot be blank.");
            }
        }
    }

    /** A proposal with neither terms nor destinations gives the use case nothing to work with. */
    public boolean isEmpty() {
        return keywords.isEmpty() && destinationIds.isEmpty();
    }
}
