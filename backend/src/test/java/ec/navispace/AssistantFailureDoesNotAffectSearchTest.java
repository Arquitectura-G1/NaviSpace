package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;

import ec.navispace.application.discovery.FallbackReason;
import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.application.discovery.RecommendCatalog;
import ec.navispace.application.discovery.Recommendation;
import ec.navispace.application.discovery.RecommendationMode;
import ec.navispace.application.discovery.RecommendationRequest;
import ec.navispace.infrastructure.discovery.AssistantClient;
import ec.navispace.infrastructure.discovery.ExternalAssistant;
import ec.navispace.infrastructure.discovery.ProviderAnswer;
import ec.navispace.infrastructure.discovery.ProviderException;
import ec.navispace.infrastructure.discovery.ProviderException.Kind;
import ec.navispace.infrastructure.discovery.SpatialDiscoveryReader;
import ec.navispace.modules.spatial.api.PublishedNetwork;
import ec.navispace.modules.spatial.api.SpatialReader;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPlace;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPoint;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * NAVI-22 acceptance: with the provider disconnected or failing, CU07 keeps searching the published
 * catalog. The chain is real from the spatial contract to the use case; only the provider is simulated.
 */
class AssistantFailureDoesNotAffectSearchTest {
    private static final UUID SPACE = UUID.randomUUID();

    private static PublishedPlace place(String name, String category) {
        return new PublishedPlace(UUID.randomUUID(), name, null, category, null, false, null);
    }

    private static final PublishedPlace HYDRAULICS = place("Laboratorio de Hidráulica", "LABORATORIO");
    private static final PublishedPlace PHYSICS = place("Laboratorio de Física", "LABORATORIO");
    private static final PublishedPlace LIBRARY = place("Biblioteca", "BIBLIOTECA");

    private static final SpatialReader SPATIAL = new SpatialReader() {
        @Override
        public Optional<PublishedNetwork> network(UUID spaceId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<List<PublishedPoint>> selectablePoints(UUID spaceId) {
            return SPACE.equals(spaceId) ? Optional.of(List.of()) : Optional.empty();
        }

        @Override
        public Optional<List<PublishedPlace>> searchablePlaces(UUID spaceId) {
            return SPACE.equals(spaceId) ? Optional.of(List.of(HYDRAULICS, PHYSICS, LIBRARY)) : Optional.empty();
        }
    };

    private static final PublicDiscovery.Reader READER = new SpatialDiscoveryReader(SPATIAL);

    /** A provider that follows a script. The last step repeats, and every call is counted. */
    private static final class ScriptedProvider implements AssistantClient {
        private final List<Supplier<ProviderAnswer>> steps;
        private int calls;

        @SafeVarargs
        ScriptedProvider(Supplier<ProviderAnswer>... steps) {
            this.steps = List.of(steps);
        }

        @Override
        public ProviderAnswer ask(String need) {
            var step = steps.get(Math.min(calls, steps.size() - 1));
            calls++;
            return step.get();
        }
    }

    private static Supplier<ProviderAnswer> fails(RuntimeException failure) {
        return () -> {
            throw failure;
        };
    }

    private static Supplier<ProviderAnswer> answers(List<String> keywords, List<String> destinations) {
        return () -> new ProviderAnswer(keywords, destinations);
    }

    private static Recommendation recommend(ScriptedProvider provider, String query) {
        return new RecommendCatalog(READER, new ExternalAssistant(provider))
                .recommend(SPACE, RecommendationRequest.of(query, null)).orElseThrow();
    }

    private static List<String> names(List<SearchItem> items) {
        return items.stream().map(SearchItem::name).toList();
    }

    @Test
    void conventionalSearchNeverAsksTheProviderAndKeepsWorking() {
        var provider = new ScriptedProvider(fails(new ProviderException(Kind.UNAVAILABLE)));
        var cu07 = new PublicDiscovery(READER).search(SPACE, "hidraulica", null, "PLACE", BigInteger.ZERO, 20)
                .orElseThrow();
        assertThat(names(cu07.items())).containsExactly("Laboratorio de Hidráulica");
        assertThat(provider.calls).isZero();
    }

    @Test
    void whateverTheProviderDoesTheVisitorStillGetsTheConventionalResult() {
        var failures = List.<Supplier<ProviderAnswer>>of(
                fails(new ProviderException(Kind.TIMEOUT)),
                fails(new ProviderException(Kind.UNAVAILABLE)),
                fails(new IllegalStateException("provider crashed")),
                () -> null,
                answers(null, null),
                answers(List.of(" "), List.of("not-an-id")));
        var reasons = List.of(FallbackReason.AI_TIMEOUT, FallbackReason.AI_UNAVAILABLE, FallbackReason.AI_UNAVAILABLE,
                FallbackReason.AI_INVALID_RESPONSE, FallbackReason.AI_INVALID_RESPONSE,
                FallbackReason.AI_INVALID_RESPONSE);
        for (int i = 0; i < failures.size(); i++) {
            var result = recommend(new ScriptedProvider(failures.get(i)), "hidraulica");
            assertThat(result.mode()).isEqualTo(RecommendationMode.CONVENTIONAL);
            assertThat(result.fallbackReason()).isEqualTo(reasons.get(i));
            assertThat(names(result.items())).containsExactly("Laboratorio de Hidráulica");
        }
    }

    @Test
    void aWorkingProviderChangesTheModeWithoutChangingTheCore() {
        var provider = new ScriptedProvider(answers(List.of("laboratorio"), List.of()));
        var result = recommend(provider, "necesito un laboratorio");
        assertThat(result.mode()).isEqualTo(RecommendationMode.AI_ASSISTED);
        assertThat(result.fallbackReason()).isNull();
        assertThat(names(result.items())).containsExactly("Laboratorio de Física", "Laboratorio de Hidráulica");
    }

    @Test
    void anInventedDestinationNeverReachesTheVisitorThroughTheWholeChain() {
        var invented = UUID.randomUUID().toString();
        var provider = new ScriptedProvider(answers(List.of(), List.of(invented, HYDRAULICS.id().toString())));
        var result = recommend(provider, "el laboratorio de agua");
        assertThat(result.mode()).isEqualTo(RecommendationMode.AI_ASSISTED);
        assertThat(names(result.items())).containsExactly("Laboratorio de Hidráulica");
    }

    @Test
    void theProviderIsRetriedOnTheNextRequestSoAnOutageIsNeverSticky() {
        var provider = new ScriptedProvider(fails(new ProviderException(Kind.TIMEOUT)),
                answers(List.of("biblioteca"), List.of()));
        assertThat(recommend(provider, "libros").mode()).isEqualTo(RecommendationMode.CONVENTIONAL);
        var recovered = recommend(provider, "libros");
        assertThat(recovered.mode()).isEqualTo(RecommendationMode.AI_ASSISTED);
        assertThat(names(recovered.items())).containsExactly("Biblioteca");
        assertThat(provider.calls).isEqualTo(2);
    }

    @Test
    void aHiddenSpaceNeverReachesTheProvider() {
        var provider = new ScriptedProvider(answers(List.of("biblioteca"), List.of()));
        var result = new RecommendCatalog(READER, new ExternalAssistant(provider))
                .recommend(UUID.randomUUID(), RecommendationRequest.of("libros", null));
        assertThat(result).isEmpty();
        assertThat(provider.calls).isZero();
    }
}
