package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.application.discovery.AssistantFailure;
import ec.navispace.application.discovery.AssistantFailure.Reason;
import ec.navispace.application.discovery.FallbackReason;
import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.PointSummary;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.application.discovery.RecommendCatalog;
import ec.navispace.application.discovery.RecommendationMode;
import ec.navispace.application.discovery.RecommendationRequest;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import ec.navispace.infrastructure.discovery.DisabledAssistant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DisabledAssistantTest {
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

    @Test
    void everyRequestIsAnsweredAsUnavailable() {
        var assistant = new DisabledAssistant();
        for (String need : new String[] {"biblioteca", "donde imprimir", "", "x".repeat(200)}) {
            assertThatThrownBy(() -> assistant.propose(need)).isInstanceOfSatisfying(AssistantFailure.class,
                    failure -> assertThat(failure.reason()).isEqualTo(Reason.UNAVAILABLE));
        }
    }

    @Test
    void withoutAProviderTheVisitorStillGetsConventionalSearch() {
        var result = new RecommendCatalog(READER, new DisabledAssistant())
                .recommend(SPACE, RecommendationRequest.of("biblioteca", null)).orElseThrow();
        assertThat(result.mode()).isEqualTo(RecommendationMode.CONVENTIONAL);
        assertThat(result.fallbackReason()).isEqualTo(FallbackReason.AI_UNAVAILABLE);
        assertThat(result.items()).containsExactly(LIBRARY);
    }
}
