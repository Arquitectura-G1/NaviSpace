package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;

import ec.navispace.application.discovery.AssistantProposal;
import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.PointSummary;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.application.discovery.RecommendCatalog;
import ec.navispace.application.discovery.RecommendationRequest;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** RN-F03-03 and determinism: the same need gives the same alternatives in the same order. */
class RecommendationOrderingTest {
    private static final UUID SPACE = UUID.randomUUID();

    private static SearchItem place(String name) {
        var id = UUID.randomUUID();
        // The category must not contain the searched word, or every place would match it.
        return new SearchItem(Kind.PLACE, id, name, null, "SALA", id, null, true, null);
    }

    private static List<SearchItem> recommend(List<SearchItem> catalog, List<String> keywords, int limit) {
        var reader = new PublicDiscovery.Reader() {
            @Override
            public Optional<List<PointSummary>> selectablePoints(UUID spaceId) {
                return Optional.of(List.of());
            }

            @Override
            public Optional<List<SearchItem>> publishedCatalog(UUID spaceId) {
                return SPACE.equals(spaceId) ? Optional.of(catalog) : Optional.empty();
            }
        };
        return new RecommendCatalog(reader, need -> new AssistantProposal(keywords, List.of()))
                .recommend(SPACE, RecommendationRequest.of("un laboratorio", limit)).orElseThrow().items();
    }

    @Test
    void anAmbiguousNeedListsEveryAlternativeSortedByName() {
        var physics = place("Laboratorio de Física");
        var chemistry = place("Laboratorio de Química");
        var hydraulics = place("Laboratorio de Hidráulica");
        var library = place("Biblioteca");
        var items = recommend(List.of(chemistry, library, physics, hydraulics), List.of("laboratorio"), 10);
        assertThat(items).containsExactly(physics, hydraulics, chemistry);
    }

    @Test
    void exactMatchesComeBeforePartialOnes() {
        var exact = place("Laboratorio");
        var prefix = place("Laboratorio de Física");
        var inside = place("Aula del laboratorio");
        var items = recommend(List.of(inside, prefix, exact), List.of("laboratorio"), 10);
        assertThat(items).containsExactly(exact, prefix, inside);
    }

    @Test
    void theOrderDoesNotDependOnTheOrderOfTheCatalogOrOfTheKeywords() {
        var catalog = new ArrayList<>(IntStream.rangeClosed(1, 6)
                .mapToObj(i -> place("Laboratorio " + i)).toList());
        var expected = recommend(catalog, List.of("laboratorio", "lab"), 10);
        Collections.reverse(catalog);
        assertThat(recommend(catalog, List.of("laboratorio", "lab"), 10)).isEqualTo(expected);
        assertThat(recommend(catalog, List.of("lab", "laboratorio"), 10)).isEqualTo(expected);
    }

    @Test
    void itemsWithTheSameNameAreOrderedByIdSoTheResultNeverShuffles() {
        var first = place("Laboratorio");
        var second = place("Laboratorio");
        var expected = List.of(first, second).stream()
                .sorted(Comparator.comparing(item -> item.id().toString())).toList();
        assertThat(recommend(List.of(first, second), List.of("laboratorio"), 10)).isEqualTo(expected);
        assertThat(recommend(List.of(second, first), List.of("laboratorio"), 10)).isEqualTo(expected);
    }

    @Test
    void theLimitKeepsTheBestRankedAlternativesOnly() {
        var catalog = IntStream.rangeClosed(1, 25)
                .mapToObj(i -> place(String.format("Laboratorio %02d", i))).toList();
        var all = recommend(catalog, List.of("laboratorio"), 20);
        assertThat(all).hasSize(20);
        assertThat(all.getFirst().name()).isEqualTo("Laboratorio 01");
        assertThat(all.getLast().name()).isEqualTo("Laboratorio 20");
        assertThat(recommend(catalog, List.of("laboratorio"), 3)).containsExactlyElementsOf(all.subList(0, 3));
        assertThat(recommend(catalog, List.of("laboratorio"), 1)).containsExactly(all.getFirst());
    }
}
