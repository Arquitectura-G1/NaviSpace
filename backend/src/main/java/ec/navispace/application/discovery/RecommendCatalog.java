package ec.navispace.application.discovery;

import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.application.discovery.PublicDiscovery.SearchResultPage;
import ec.navispace.domain.discovery.SearchCriteria;
import java.math.BigInteger;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * CU08: recommendations for a need written in natural language.
 *
 * <p>The published catalog is the only authority (RN-F03-02). The assistant, reached only through
 * {@link AssistantPort}, proposes search terms; every result is taken from the catalog. When the
 * assistant fails, the visitor continues with conventional search, the same one CU07 uses
 * (RN-F03-05). This class knows nothing about any provider, HTTP or SQL.
 */
public final class RecommendCatalog {
    private final PublicDiscovery.Reader reader;
    private final PublicDiscovery discovery;
    private final AssistantPort assistant;

    public RecommendCatalog(PublicDiscovery.Reader reader, AssistantPort assistant) {
        this.reader = Objects.requireNonNull(reader);
        this.assistant = Objects.requireNonNull(assistant);
        this.discovery = new PublicDiscovery(reader);
    }

    /**
     * Empty optional means the space is not publicly consultable. The assistant is not called in
     * that case, so a hidden space never sends anything to a provider.
     */
    public Optional<Recommendation> recommend(UUID spaceId, RecommendationRequest request) {
        Objects.requireNonNull(request);
        return reader.publishedCatalog(spaceId).map(catalog -> answer(spaceId, catalog, request));
    }

    private Recommendation answer(UUID spaceId, List<SearchItem> catalog, RecommendationRequest request) {
        AssistantProposal proposal;
        try {
            proposal = assistant.propose(request.query());
        } catch (AssistantFailure failure) {
            return conventional(spaceId, request, FallbackReason.from(failure.reason()));
        }
        return Recommendation.assisted(rank(catalog, proposal.keywords(), request.limit()));
    }

    private Recommendation conventional(UUID spaceId, RecommendationRequest request, FallbackReason reason) {
        try {
            List<SearchItem> items = discovery.search(spaceId, request.query(), null, null, BigInteger.ZERO,
                            request.limit())
                    .map(SearchResultPage::items).orElse(List.of());
            return Recommendation.conventional(reason, items);
        } catch (IllegalArgumentException withoutLetters) {
            // A query made only of marks has nothing to match. That is "no results", not an error.
            return Recommendation.conventional(reason, List.of());
        }
    }

    private record Ranked(SearchItem item, int rank) {}

    /** Same matching as CU07, with the best rank over all the assistant's terms. */
    private static List<SearchItem> rank(List<SearchItem> catalog, List<String> keywords, int limit) {
        List<SearchCriteria> criteria = keywords.stream().map(RecommendCatalog::criteria)
                .flatMap(Optional::stream).toList();
        return catalog.stream()
                .map(item -> new Ranked(item, bestRank(criteria, item)))
                .filter(ranked -> ranked.rank() != SearchCriteria.NO_MATCH)
                .sorted(Comparator.comparingInt(Ranked::rank)
                        .thenComparing(ranked -> SearchCriteria.normalize(ranked.item().name()))
                        .thenComparing(ranked -> ranked.item().id().toString())
                        .thenComparing(ranked -> ranked.item().kind()))
                .limit(limit)
                .map(Ranked::item)
                .toList();
    }

    private static int bestRank(List<SearchCriteria> criteria, SearchItem item) {
        int best = SearchCriteria.NO_MATCH;
        for (SearchCriteria candidate : criteria) {
            best = Math.min(best, candidate.rank(item.kind(), item.name(), item.code(), item.category()));
        }
        return best;
    }

    /** A term that cannot be matched (too long, or only marks) is skipped, never an error. */
    private static Optional<SearchCriteria> criteria(String keyword) {
        try {
            return Optional.of(new SearchCriteria(keyword, null, null));
        } catch (IllegalArgumentException unusable) {
            return Optional.empty();
        }
    }
}
