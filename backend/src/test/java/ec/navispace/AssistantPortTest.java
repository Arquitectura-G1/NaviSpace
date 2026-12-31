package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.application.discovery.AssistantFailure;
import ec.navispace.application.discovery.AssistantFailure.Reason;
import ec.navispace.application.discovery.AssistantPort;
import ec.navispace.application.discovery.AssistantProposal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AssistantPortTest {
    @Test
    void proposalCopiesItsListsSoLaterChangesCannotAlterIt() {
        var keywords = new ArrayList<>(List.of("laboratorio"));
        var ids = new ArrayList<>(List.of(UUID.randomUUID()));
        var proposal = new AssistantProposal(keywords, ids);
        keywords.clear();
        ids.clear();
        assertThat(proposal.keywords()).containsExactly("laboratorio");
        assertThat(proposal.destinationIds()).hasSize(1);
        assertThatThrownBy(() -> proposal.keywords().add("otro")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void proposalRejectsMissingListsNullElementsAndBlankKeywords() {
        assertThatThrownBy(() -> new AssistantProposal(null, List.of())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AssistantProposal(List.of(), null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AssistantProposal(Arrays.asList("a", null), List.of()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AssistantProposal(List.of(" "), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void proposalWithoutTermsOrDestinationsIsEmpty() {
        assertThat(new AssistantProposal(List.of(), List.of()).isEmpty()).isTrue();
        assertThat(new AssistantProposal(List.of("biblioteca"), List.of()).isEmpty()).isFalse();
        assertThat(new AssistantProposal(List.of(), List.of(UUID.randomUUID())).isEmpty()).isFalse();
    }

    @Test
    void failureHasAFixedMessagePerReasonAndNeverRepeatsTheCause() {
        var cause = new IllegalStateException("provider said: key=secret-123");
        for (Reason reason : Reason.values()) {
            var failure = new AssistantFailure(reason, cause);
            assertThat(failure.reason()).isEqualTo(reason);
            assertThat(failure.getMessage()).doesNotContain("secret-123").doesNotContain("provider said");
            assertThat(failure.getCause()).isSameAs(cause);
        }
        assertThat(new AssistantFailure(Reason.TIMEOUT).getMessage()).isEqualTo("The assistant did not answer in time.");
        assertThatThrownBy(() -> new AssistantFailure(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void portSpeaksOnlyInTermsOfTheCore() throws Exception {
        var method = AssistantPort.class.getMethod("propose", String.class);
        assertThat(method.getReturnType()).isEqualTo(AssistantProposal.class);
        assertThat(AssistantPort.class.getMethods()).hasSize(1);
        assertThat(AssistantPort.class.getPackageName()).isEqualTo("ec.navispace.application.discovery");
    }
}
