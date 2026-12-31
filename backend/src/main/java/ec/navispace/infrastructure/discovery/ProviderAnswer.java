package ec.navispace.infrastructure.discovery;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What a provider returned, still untrusted. The values are kept exactly as the provider wrote them:
 * lists may be missing, and entries may be null, blank or not valid identifiers. Judging them is the
 * job of the external assistant adapter, not of this record.
 */
public record ProviderAnswer(List<String> keywords, List<String> destinations) {
    public ProviderAnswer {
        keywords = copy(keywords);
        destinations = copy(destinations);
    }

    /** A defensive copy that keeps nulls: unlike List.copyOf, it does not reject what it has to judge. */
    private static List<String> copy(List<String> values) {
        return values == null ? null : Collections.unmodifiableList(new ArrayList<>(values));
    }
}
