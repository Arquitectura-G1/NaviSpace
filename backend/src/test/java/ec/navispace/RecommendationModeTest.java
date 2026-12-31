package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.application.discovery.AssistantFailure;
import ec.navispace.application.discovery.FallbackReason;
import ec.navispace.application.discovery.RecommendationMode;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class RecommendationModeTest {
    @Test
    void modeNamesMatchTheOpenApiEnum() {
        assertThat(Arrays.stream(RecommendationMode.values()).map(Enum::name))
                .containsExactly("AI_ASSISTED", "CONVENTIONAL");
    }

    @Test
    void fallbackReasonNamesMatchTheOpenApiEnum() {
        assertThat(Arrays.stream(FallbackReason.values()).map(Enum::name))
                .containsExactly("AI_UNAVAILABLE", "AI_TIMEOUT", "AI_INVALID_RESPONSE");
    }

    @Test
    void everyAssistantFailureHasAGenericFallbackReason() {
        assertThat(FallbackReason.from(AssistantFailure.Reason.UNAVAILABLE)).isEqualTo(FallbackReason.AI_UNAVAILABLE);
        assertThat(FallbackReason.from(AssistantFailure.Reason.TIMEOUT)).isEqualTo(FallbackReason.AI_TIMEOUT);
        assertThat(FallbackReason.from(AssistantFailure.Reason.INVALID_RESPONSE))
                .isEqualTo(FallbackReason.AI_INVALID_RESPONSE);
        assertThat(FallbackReason.values()).hasSameSizeAs(AssistantFailure.Reason.values());
    }

    @Test
    void aMissingReasonIsRejected() {
        assertThatThrownBy(() -> FallbackReason.from(null)).isInstanceOf(NullPointerException.class);
    }
}
