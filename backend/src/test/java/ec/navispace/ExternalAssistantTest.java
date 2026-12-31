package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.application.discovery.AssistantFailure;
import ec.navispace.application.discovery.AssistantFailure.Reason;
import ec.navispace.application.discovery.AssistantProposal;
import ec.navispace.infrastructure.discovery.AssistantClient;
import ec.navispace.infrastructure.discovery.ExternalAssistant;
import ec.navispace.infrastructure.discovery.ProviderAnswer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ExternalAssistantTest {
    private static ExternalAssistant answering(ProviderAnswer answer) {
        AssistantClient client = need -> answer;
        return new ExternalAssistant(client);
    }

    private static void assertInvalid(ExternalAssistant assistant) {
        assertThatThrownBy(() -> assistant.propose("necesidad")).isInstanceOfSatisfying(AssistantFailure.class,
                failure -> assertThat(failure.reason()).isEqualTo(Reason.INVALID_RESPONSE));
    }

    @Test
    void aGoodAnswerBecomesAProposalOfTheCore() {
        var id = UUID.randomUUID();
        var proposal = answering(new ProviderAnswer(List.of("laboratorio", "hidraulica"), List.of(id.toString())))
                .propose("necesito un laboratorio");
        assertThat(proposal.keywords()).containsExactly("laboratorio", "hidraulica");
        assertThat(proposal.destinationIds()).containsExactly(id);
    }

    @Test
    void theClientReceivesTheNeedUnchanged() {
        var received = new ArrayList<String>();
        AssistantClient client = need -> {
            received.add(need);
            return new ProviderAnswer(List.of("biblioteca"), List.of());
        };
        new ExternalAssistant(client).propose("donde puedo estudiar");
        assertThat(received).containsExactly("donde puedo estudiar");
    }

    @Test
    void keywordsAreTrimmedFilteredAndDeduplicatedIgnoringCase() {
        var tooLong = "x".repeat(ExternalAssistant.MAX_KEYWORD_LENGTH + 1);
        var proposal = answering(new ProviderAnswer(
                Arrays.asList("  Biblioteca ", null, " ", "biblioteca", tooLong, "Copias"), List.of()))
                .propose("necesidad");
        assertThat(proposal.keywords()).containsExactly("Biblioteca", "Copias");
    }

    @Test
    void keywordsAreCappedAtTheFirstTen() {
        var many = IntStream.rangeClosed(1, 15).mapToObj(i -> "termino" + i).toList();
        var proposal = answering(new ProviderAnswer(many, List.of())).propose("necesidad");
        assertThat(proposal.keywords()).hasSize(ExternalAssistant.MAX_KEYWORDS)
                .containsExactlyElementsOf(many.subList(0, 10));
    }

    @Test
    void onlyCanonicalUuidsSurviveAndRepeatsAreDropped() {
        var id = UUID.randomUUID();
        var proposal = answering(new ProviderAnswer(List.of("biblioteca"), Arrays.asList(
                "not-a-uuid", "1-1-1-1-1", null, " " + id.toString().toUpperCase() + " ", id.toString(), "")))
                .propose("necesidad");
        assertThat(proposal.destinationIds()).containsExactly(id);
    }

    @Test
    void destinationsAreCappedAtTheFirstTwenty() {
        var ids = IntStream.range(0, 30).mapToObj(i -> UUID.randomUUID()).toList();
        var proposal = answering(new ProviderAnswer(null, ids.stream().map(UUID::toString).toList()))
                .propose("necesidad");
        assertThat(proposal.destinationIds()).hasSize(ExternalAssistant.MAX_DESTINATIONS)
                .containsExactlyElementsOf(ids.subList(0, 20));
    }

    @Test
    void anAnswerWithOnlyDestinationsIsStillUsable() {
        var id = UUID.randomUUID();
        AssistantProposal proposal = answering(new ProviderAnswer(null, List.of(id.toString()))).propose("necesidad");
        assertThat(proposal.keywords()).isEmpty();
        assertThat(proposal.destinationIds()).containsExactly(id);
    }

    @Test
    void anAnswerWithNothingUsableIsAnInvalidResponse() {
        assertInvalid(answering(null));
        assertInvalid(answering(new ProviderAnswer(null, null)));
        assertInvalid(answering(new ProviderAnswer(List.of(), List.of())));
        assertInvalid(answering(new ProviderAnswer(Arrays.asList(" ", null), List.of("not-a-uuid", "1-1-1-1-1"))));
    }
}
