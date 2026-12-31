package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.application.discovery.FallbackReason;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.application.discovery.Recommendation;
import ec.navispace.application.discovery.RecommendationMode;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class RecommendationTest {
    private static SearchItem item(String name) {
        var id = UUID.randomUUID();
        return new SearchItem(Kind.PLACE, id, name, null, "LABORATORIO", id, null, false, null);
    }

    @Test
    void assistedAnswerHasNoFallbackReasonAndNoPromotions() {
        var result = Recommendation.assisted(List.of(item("Biblioteca")));
        assertThat(result.mode()).isEqualTo(RecommendationMode.AI_ASSISTED);
        assertThat(result.fallbackReason()).isNull();
        assertThat(result.promotions()).isEmpty();
        assertThat(result.items()).hasSize(1);
    }

    @Test
    void conventionalAnswerAlwaysStatesItsReason() {
        var result = Recommendation.conventional(FallbackReason.AI_TIMEOUT, List.of());
        assertThat(result.mode()).isEqualTo(RecommendationMode.CONVENTIONAL);
        assertThat(result.fallbackReason()).isEqualTo(FallbackReason.AI_TIMEOUT);
        assertThat(result.items()).isEmpty();
        assertThatThrownBy(() -> Recommendation.conventional(null, List.of()))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void inconsistentModeAndReasonAreRejected() {
        assertThatThrownBy(() -> new Recommendation(RecommendationMode.AI_ASSISTED,
                FallbackReason.AI_UNAVAILABLE, List.of(), List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Recommendation(RecommendationMode.CONVENTIONAL, null, List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Recommendation(null, null, List.of(), List.of()))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void itemsAreCappedAtTheContractLimitAndCopied() {
        var twenty = IntStream.range(0, Recommendation.MAX_ITEMS).mapToObj(i -> item("Lugar " + i)).toList();
        assertThat(Recommendation.assisted(twenty).items()).hasSize(20);
        var tooMany = new ArrayList<>(twenty);
        tooMany.add(item("Uno de más"));
        assertThatThrownBy(() -> Recommendation.assisted(tooMany)).isInstanceOf(IllegalArgumentException.class);

        var source = new ArrayList<>(List.of(item("Biblioteca")));
        var result = Recommendation.assisted(source);
        source.clear();
        assertThat(result.items()).hasSize(1);
        assertThatThrownBy(() -> result.items().add(item("Otro"))).isInstanceOf(UnsupportedOperationException.class);
    }
}
