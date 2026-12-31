package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.infrastructure.discovery.AssistantClient;
import ec.navispace.infrastructure.discovery.ProviderAnswer;
import ec.navispace.infrastructure.discovery.ProviderException;
import ec.navispace.infrastructure.discovery.ProviderException.Kind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProviderBoundaryTest {
    @Test
    void anAnswerKeepsUntrustedValuesExactlyAsTheProviderWroteThem() {
        var raw = Arrays.asList("laboratorio", " ", null);
        var answer = new ProviderAnswer(raw, List.of("not-a-uuid"));
        assertThat(answer.keywords()).containsExactly("laboratorio", " ", null);
        assertThat(answer.destinations()).containsExactly("not-a-uuid");
    }

    @Test
    void missingListsStayMissingSoTheAdapterCanJudgeThem() {
        var answer = new ProviderAnswer(null, null);
        assertThat(answer.keywords()).isNull();
        assertThat(answer.destinations()).isNull();
    }

    @Test
    void anAnswerCopiesItsListsAndCannotBeChanged() {
        var source = new ArrayList<>(List.of("biblioteca"));
        var answer = new ProviderAnswer(source, List.of());
        source.clear();
        assertThat(answer.keywords()).containsExactly("biblioteca");
        assertThatThrownBy(() -> answer.keywords().add("otro")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void aProviderFailureHasAFixedMessageAndNeverRepeatsTheCause() {
        var cause = new IllegalStateException("HTTP 401 for key=secret-42");
        for (Kind kind : Kind.values()) {
            var failure = new ProviderException(kind, cause);
            assertThat(failure.kind()).isEqualTo(kind);
            assertThat(failure.getMessage()).doesNotContain("secret-42").doesNotContain("401");
            assertThat(failure.getCause()).isSameAs(cause);
        }
        assertThat(new ProviderException(Kind.TIMEOUT).getMessage()).isEqualTo("The provider did not answer in time.");
        assertThat(new ProviderException(Kind.UNAVAILABLE).getMessage()).isEqualTo("The provider is not available.");
        assertThatThrownBy(() -> new ProviderException(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void theClientBoundarySpeaksOnlyInProviderTerms() throws Exception {
        var method = AssistantClient.class.getMethod("ask", String.class);
        assertThat(method.getReturnType()).isEqualTo(ProviderAnswer.class);
        assertThat(AssistantClient.class.getMethods()).hasSize(1);
    }
}
