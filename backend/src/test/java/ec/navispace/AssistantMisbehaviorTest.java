package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.application.discovery.AssistantPort;
import ec.navispace.application.discovery.AssistantProposal;
import ec.navispace.application.discovery.FallbackReason;
import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.PointSummary;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.application.discovery.RecommendCatalog;
import ec.navispace.application.discovery.Recommendation;
import ec.navispace.application.discovery.RecommendationMode;
import ec.navispace.application.discovery.RecommendationRequest;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The visitor always gets an answer, whatever the assistant does. */
class AssistantMisbehaviorTest {
    private static final UUID SPACE = UUID.randomUUID();
    private static final UUID LIBRARY_ID = UUID.randomUUID();
    private static final SearchItem LIBRARY = new SearchItem(Kind.PLACE, LIBRARY_ID, "Biblioteca", null,
            "BIBLIOTECA", LIBRARY_ID, null, true, null);

    private static final PublicDiscovery.Reader READER = new PublicDiscovery.Reader() {
        @Override
        public Optional<List<PointSummary>> selectablePoints(UUID spaceId) {
            return Optional.of(List.of());
        }

        @Override
        public Optional<List<SearchItem>> publishedCatalog(UUID spaceId) {
            return SPACE.equals(spaceId) ? Optional.of(List.of(LIBRARY)) : Optional.empty();
        }
    };

    private static Recommendation ask(AssistantPort assistant) {
        return new RecommendCatalog(READER, assistant).recommend(SPACE, RecommendationRequest.of("biblioteca", null))
                .orElseThrow();
    }

    private static void assertConventional(Recommendation result, FallbackReason reason) {
        assertThat(result.mode()).isEqualTo(RecommendationMode.CONVENTIONAL);
        assertThat(result.fallbackReason()).isEqualTo(reason);
        assertThat(result.items()).containsExactly(LIBRARY);
    }

    @Test
    void anEmptyProposalIsAnInvalidResponseAndConventionalSearchAnswers() {
        assertConventional(ask(need -> new AssistantProposal(List.of(), List.of())),
                FallbackReason.AI_INVALID_RESPONSE);
    }

    @Test
    void aNullProposalBreaksThePortContractAndCountsAsAnInvalidResponse() {
        assertConventional(ask(need -> null), FallbackReason.AI_INVALID_RESPONSE);
    }

    @Test
    void anyUnexpectedExceptionCountsAsUnavailableAndNothingOfItLeaks() {
        for (RuntimeException broken : List.of(new IllegalStateException("provider said key=secret-9"),
                new NullPointerException("secret-9"), new UnsupportedOperationException())) {
            var result = ask(need -> {
                throw broken;
            });
            assertConventional(result, FallbackReason.AI_UNAVAILABLE);
            assertThat(result.toString()).doesNotContain("secret-9");
        }
    }

    @Test
    void realErrorsOfTheJvmAreNotSwallowed() {
        assertThatThrownBy(() -> ask(need -> {
            throw new InternalError("not an assistant problem");
        })).isInstanceOf(InternalError.class);
    }
}
