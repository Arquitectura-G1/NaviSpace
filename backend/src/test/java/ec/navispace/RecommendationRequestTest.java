package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.application.discovery.RecommendationRequest;
import org.junit.jupiter.api.Test;

class RecommendationRequestTest {
    @Test
    void queryIsTrimmedAndTheLimitDefaultsToTen() {
        var request = RecommendationRequest.of("  donde puedo imprimir  ", null);
        assertThat(request.query()).isEqualTo("donde puedo imprimir");
        assertThat(request.limit()).isEqualTo(RecommendationRequest.DEFAULT_LIMIT).isEqualTo(10);
    }

    @Test
    void missingOrBlankQueryIsRejected() {
        for (String query : new String[] {null, "", "   ", "\t\n"}) {
            assertThatThrownBy(() -> RecommendationRequest.of(query, 5)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void queryLengthIsLimitedAfterTrimming() {
        var allowed = "a".repeat(RecommendationRequest.MAX_QUERY_LENGTH);
        assertThat(RecommendationRequest.of(allowed, 5).query()).hasSize(200);
        assertThat(RecommendationRequest.of("  " + allowed + "  ", 5).query()).hasSize(200);
        assertThatThrownBy(() -> RecommendationRequest.of(allowed + "a", 5))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void limitMustBeBetweenOneAndTwenty() {
        assertThat(RecommendationRequest.of("biblioteca", 1).limit()).isEqualTo(1);
        assertThat(RecommendationRequest.of("biblioteca", 20).limit()).isEqualTo(20);
        for (int invalid : new int[] {0, -1, 21, 1000}) {
            assertThatThrownBy(() -> RecommendationRequest.of("biblioteca", invalid))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
