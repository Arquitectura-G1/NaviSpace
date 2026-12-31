package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import ec.navispace.application.discovery.AssistantFailure;
import ec.navispace.application.discovery.AssistantFailure.Reason;
import ec.navispace.application.discovery.FallbackReason;
import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.PointSummary;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.application.discovery.RecommendCatalog;
import ec.navispace.application.discovery.RecommendationMode;
import ec.navispace.application.discovery.RecommendationRequest;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import ec.navispace.infrastructure.discovery.AssistantClient;
import ec.navispace.infrastructure.discovery.ExternalAssistant;
import ec.navispace.infrastructure.discovery.ProviderException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class ExternalAssistantFailuresTest {
    private final Logger logger = (Logger) LoggerFactory.getLogger(ExternalAssistant.class);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

    @BeforeEach
    void captureLogs() {
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void releaseLogs() {
        logger.detachAppender(logs);
    }

    private static ExternalAssistant failingWith(RuntimeException failure) {
        AssistantClient client = need -> {
            throw failure;
        };
        return new ExternalAssistant(client);
    }

    private static void assertFailsWith(ExternalAssistant assistant, Reason reason) {
        assertThatThrownBy(() -> assistant.propose("necesidad")).isInstanceOfSatisfying(AssistantFailure.class,
                failure -> assertThat(failure.reason()).isEqualTo(reason));
    }

    @Test
    void providerTimeoutAndUnavailabilityMapToTheirAssistantReasons() {
        assertFailsWith(failingWith(new ProviderException(ProviderException.Kind.TIMEOUT)), Reason.TIMEOUT);
        assertFailsWith(failingWith(new ProviderException(ProviderException.Kind.UNAVAILABLE)), Reason.UNAVAILABLE);
    }

    @Test
    void anUnexpectedClientExceptionIsUnavailableAndItsTextDoesNotSurface() {
        var secret = new IllegalStateException("HTTP 401, api key=secret-7");
        assertThatThrownBy(() -> failingWith(secret).propose("necesidad")).isInstanceOfSatisfying(
                AssistantFailure.class, failure -> {
                    assertThat(failure.reason()).isEqualTo(Reason.UNAVAILABLE);
                    assertThat(failure.getMessage()).doesNotContain("secret-7");
                });
    }

    @Test
    void realErrorsOfTheJvmAreNotSwallowed() {
        AssistantClient client = need -> {
            throw new InternalError("not a provider problem");
        };
        assertThatThrownBy(() -> new ExternalAssistant(client).propose("necesidad"))
                .isInstanceOf(InternalError.class);
    }

    @Test
    void failuresAreLoggedWithoutProviderTextOrStackTraces() {
        var cause = new RuntimeException("key=secret-7");
        assertFailsWith(failingWith(new ProviderException(ProviderException.Kind.TIMEOUT, cause)), Reason.TIMEOUT);
        assertFailsWith(failingWith(new IllegalStateException("key=secret-7")), Reason.UNAVAILABLE);
        assertThat(logs.list).hasSize(2);
        for (ILoggingEvent event : logs.list) {
            assertThat(event.getFormattedMessage()).doesNotContain("secret-7");
            assertThat(event.getThrowableProxy()).isNull();
        }
        assertThat(logs.list.get(0).getFormattedMessage()).contains("TIMEOUT");
        assertThat(logs.list.get(1).getFormattedMessage()).contains("IllegalStateException");
    }

    @Test
    void aTimeoutReachesTheVisitorAsConventionalSearchWithATimeoutReason() {
        var id = UUID.randomUUID();
        var library = new SearchItem(Kind.PLACE, id, "Biblioteca", null, "BIBLIOTECA", id, null, true, null);
        var reader = new PublicDiscovery.Reader() {
            @Override
            public Optional<List<PointSummary>> selectablePoints(UUID spaceId) {
                return Optional.of(List.of());
            }

            @Override
            public Optional<List<SearchItem>> publishedCatalog(UUID spaceId) {
                return Optional.of(List.of(library));
            }
        };
        var assistant = failingWith(new ProviderException(ProviderException.Kind.TIMEOUT));
        var result = new RecommendCatalog(reader, assistant)
                .recommend(UUID.randomUUID(), RecommendationRequest.of("biblioteca", null)).orElseThrow();
        assertThat(result.mode()).isEqualTo(RecommendationMode.CONVENTIONAL);
        assertThat(result.fallbackReason()).isEqualTo(FallbackReason.AI_TIMEOUT);
        assertThat(result.items()).containsExactly(library);
    }
}
