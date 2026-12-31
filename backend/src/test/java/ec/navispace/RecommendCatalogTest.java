package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;

import ec.navispace.application.discovery.AssistantFailure;
import ec.navispace.application.discovery.AssistantFailure.Reason;
import ec.navispace.application.discovery.AssistantPort;
import ec.navispace.application.discovery.AssistantProposal;
import ec.navispace.application.discovery.FallbackReason;
import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.PointSummary;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.application.discovery.RecommendCatalog;
import ec.navispace.application.discovery.RecommendationMode;
import ec.navispace.application.discovery.RecommendationRequest;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class RecommendCatalogTest {
    private static final UUID SPACE = UUID.randomUUID();

    private static SearchItem item(Kind kind, String name, String code, String category) {
        var id = UUID.randomUUID();
        return new SearchItem(kind, id, name, code, category, id, null, true, null);
    }

    private static final SearchItem LAB = item(Kind.PLACE, "Laboratorio de Hidráulica", "lab-hid", "LABORATORIO");
    private static final SearchItem LIBRARY = item(Kind.PLACE, "Biblioteca", null, "BIBLIOTECA");
    private static final SearchItem COPIES = item(Kind.SERVICE, "Copias e impresiones", null, "SERVICIO");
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

    private static RecommendCatalog with(AssistantPort assistant) {
        return new RecommendCatalog(READER, assistant);
    }

    private static AssistantPort answering(String... keywords) {
        return need -> new AssistantProposal(List.of(keywords), List.of());
    }

    private static AssistantPort failing(Reason reason) {
        return need -> {
            throw new AssistantFailure(reason);
        };
    }

    @Test
    void assistedAnswerRanksTheCatalogWithTheAssistantKeywords() {
        var result = with(answering("copias", "imprimir")).recommend(SPACE,
                RecommendationRequest.of("donde puedo imprimir mi tesis", null)).orElseThrow();
        assertThat(result.mode()).isEqualTo(RecommendationMode.AI_ASSISTED);
        assertThat(result.fallbackReason()).isNull();
        assertThat(result.items()).containsExactly(COPIES);
        assertThat(result.promotions()).isEmpty();
    }

    @Test
    void keywordsIgnoreAccentsAndCaseLikeConventionalSearch() {
        var result = with(answering("HIDRÁULICA")).recommend(SPACE,
                RecommendationRequest.of("necesito el laboratorio", 5)).orElseThrow();
        assertThat(result.items()).containsExactly(LAB);
    }

    @Test
    void everyAssistantFailureFallsBackToConventionalSearchWithItsReason() {
        var expected = List.of(FallbackReason.AI_UNAVAILABLE, FallbackReason.AI_TIMEOUT,
                FallbackReason.AI_INVALID_RESPONSE);
        var seen = new ArrayList<FallbackReason>();
        for (Reason reason : Reason.values()) {
            var result = with(failing(reason)).recommend(SPACE, RecommendationRequest.of("hidraulica", null))
                    .orElseThrow();
            assertThat(result.mode()).isEqualTo(RecommendationMode.CONVENTIONAL);
            assertThat(result.items()).containsExactly(LAB);
            seen.add(result.fallbackReason());
        }
        assertThat(seen).containsExactlyElementsOf(expected);
    }

    @Test
    void conventionalFallbackWithAQueryOfOnlyMarksIsAnEmptyAnswerNotAnError() {
        var result = with(failing(Reason.UNAVAILABLE)).recommend(SPACE, RecommendationRequest.of("́", null))
                .orElseThrow();
        assertThat(result.mode()).isEqualTo(RecommendationMode.CONVENTIONAL);
        assertThat(result.items()).isEmpty();
    }

    @Test
    void hiddenSpaceGivesNothingAndNeverCallsTheAssistant() {
        var calls = new AtomicInteger();
        AssistantPort counting = need -> {
            calls.incrementAndGet();
            return new AssistantProposal(List.of("biblioteca"), List.of());
        };
        assertThat(with(counting).recommend(UUID.randomUUID(), RecommendationRequest.of("libros", null))).isEmpty();
        assertThat(calls).hasValue(0);
    }

    @Test
    void assistantReceivesOnlyTheTrimmedQuery() {
        var received = new ArrayList<String>();
        AssistantPort capturing = need -> {
            received.add(need);
            return new AssistantProposal(List.of("biblioteca"), List.of());
        };
        with(capturing).recommend(SPACE, RecommendationRequest.of("  quiero estudiar  ", null));
        assertThat(received).containsExactly("quiero estudiar");
    }

    @Test
    void noMatchesIsAnEmptyAssistedAnswer() {
        var result = with(answering("zzzz")).recommend(SPACE, RecommendationRequest.of("algo raro", null))
                .orElseThrow();
        assertThat(result.mode()).isEqualTo(RecommendationMode.AI_ASSISTED);
        assertThat(result.items()).isEmpty();
    }

    @Test
    void unusableKeywordsAreSkippedWithoutFailing() {
        var result = with(answering("́", "biblioteca")).recommend(SPACE,
                RecommendationRequest.of("libros", null)).orElseThrow();
        assertThat(result.items()).containsExactly(LIBRARY);
    }
}
