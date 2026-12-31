package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;

import ec.navispace.application.discovery.AssistantPort;
import ec.navispace.application.discovery.AssistantProposal;
import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.PointSummary;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.application.discovery.RecommendCatalog;
import ec.navispace.application.discovery.RecommendationMode;
import ec.navispace.application.discovery.RecommendationRequest;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** RN-F03-05 and FA02: the assistant can never add a destination that is not in the catalog. */
class AssistantInventionsTest {
    private static final UUID SPACE = UUID.randomUUID();

    private static SearchItem place(String name, String category) {
        var id = UUID.randomUUID();
        return new SearchItem(Kind.PLACE, id, name, null, category, id, null, true, null);
    }

    private static final SearchItem LAB = place("Laboratorio de Hidráulica", "LABORATORIO");
    private static final SearchItem LIBRARY = place("Biblioteca", "BIBLIOTECA");
    private static final UUID COPIES_PLACE = UUID.randomUUID();
    private static final SearchItem COPIES = new SearchItem(Kind.SERVICE, UUID.randomUUID(),
            "Copias e impresiones", null, "SERVICIO", COPIES_PLACE, null, true, null);
    private static final List<SearchItem> CATALOG = List.of(LAB, LIBRARY, COPIES);

    private static final PublicDiscovery.Reader READER = new PublicDiscovery.Reader() {
        @Override
        public Optional<List<PointSummary>> selectablePoints(UUID spaceId) {
            return Optional.of(List.of());
        }

        @Override
        public Optional<List<SearchItem>> publishedCatalog(UUID spaceId) {
            return SPACE.equals(spaceId) ? Optional.of(CATALOG) : Optional.empty();
        }
    };

    private static List<SearchItem> recommend(AssistantProposal proposal, int limit) {
        AssistantPort assistant = need -> proposal;
        return new RecommendCatalog(READER, assistant)
                .recommend(SPACE, RecommendationRequest.of("una necesidad", limit)).orElseThrow().items();
    }

    @Test
    void anInventedDestinationIsDiscardedAndARealOneIsKept() {
        var invented = UUID.randomUUID();
        var items = recommend(new AssistantProposal(List.of(), List.of(invented, LAB.id())), 10);
        assertThat(items).containsExactly(LAB);
    }

    @Test
    void onlyInventedDestinationsGiveAnEmptyAssistedAnswerNotAnError() {
        var result = new RecommendCatalog(READER, need -> new AssistantProposal(List.of(),
                List.of(UUID.randomUUID(), UUID.randomUUID())))
                .recommend(SPACE, RecommendationRequest.of("algo", null)).orElseThrow();
        assertThat(result.mode()).isEqualTo(RecommendationMode.AI_ASSISTED);
        assertThat(result.items()).isEmpty();
    }

    @Test
    void suggestedDestinationsComeFirstThenKeywordMatchesWithoutRepeating() {
        var items = recommend(new AssistantProposal(List.of("biblioteca", "copias"),
                List.of(COPIES.id(), LIBRARY.id())), 10);
        assertThat(items).containsExactly(COPIES, LIBRARY);
    }

    @Test
    void theLimitAppliesToTheWholeCombinationInTheAssistantOrder() {
        var items = recommend(new AssistantProposal(List.of(), List.of(COPIES.id(), LAB.id(), LIBRARY.id())), 2);
        assertThat(items).containsExactly(COPIES, LAB);
    }

    @Test
    void aPlaceIdIsNotAcceptedAsAServiceReference() {
        var items = recommend(new AssistantProposal(List.of(), List.of(COPIES_PLACE)), 10);
        assertThat(items).isEmpty();
    }

    @Test
    void aDestinationOfAnotherSpaceIsTreatedAsInvented() {
        var foreign = place("Cafetería de otro espacio", "CAFETERIA");
        var items = recommend(new AssistantProposal(List.of(), List.of(foreign.id())), 10);
        assertThat(items).isEmpty();
    }
}
