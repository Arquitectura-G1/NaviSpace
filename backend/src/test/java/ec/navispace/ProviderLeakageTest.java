package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import ec.navispace.application.discovery.AssistantFailure;
import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.application.discovery.RecommendCatalog;
import ec.navispace.application.discovery.Recommendation;
import ec.navispace.application.discovery.RecommendationRequest;
import ec.navispace.infrastructure.discovery.AssistantClient;
import ec.navispace.infrastructure.discovery.ExternalAssistant;
import ec.navispace.infrastructure.discovery.ProviderAnswer;
import ec.navispace.infrastructure.discovery.ProviderException;
import ec.navispace.infrastructure.discovery.SpatialDiscoveryReader;
import ec.navispace.modules.spatial.api.PublishedNetwork;
import ec.navispace.modules.spatial.api.SpatialReader;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPlace;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPoint;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/**
 * OpenAPI, CU08: "No revelar respuesta ni credenciales del proveedor" and "No transmitir secretos ni
 * datos personales al proveedor". Everything the provider says is hostile until proven otherwise.
 */
class ProviderLeakageTest {
    private static final String SECRET = "SECRET-KEY-123";
    private static final UUID SPACE = UUID.randomUUID();
    private static final PublishedPlace LIBRARY = new PublishedPlace(UUID.randomUUID(), "Biblioteca", null,
            "BIBLIOTECA", null, false, null);

    private static final SpatialReader SPATIAL = new SpatialReader() {
        @Override
        public Optional<PublishedNetwork> network(UUID spaceId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<List<PublishedPoint>> selectablePoints(UUID spaceId) {
            return Optional.of(List.of());
        }

        @Override
        public Optional<List<PublishedPlace>> searchablePlaces(UUID spaceId) {
            return SPACE.equals(spaceId) ? Optional.of(List.of(LIBRARY)) : Optional.empty();
        }
    };

    private static final PublicDiscovery.Reader READER = new SpatialDiscoveryReader(SPATIAL);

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

    private static Recommendation recommend(AssistantClient client, String query) {
        return new RecommendCatalog(READER, new ExternalAssistant(client))
                .recommend(SPACE, RecommendationRequest.of(query, null)).orElseThrow();
    }

    @Test
    void providerErrorTextNeverReachesTheResultTheMessagesOrTheLogs() {
        var failures = List.<RuntimeException>of(
                new ProviderException(ProviderException.Kind.TIMEOUT, new RuntimeException("Bearer " + SECRET)),
                new ProviderException(ProviderException.Kind.UNAVAILABLE, new RuntimeException("401 " + SECRET)),
                new IllegalStateException("provider said: " + SECRET));
        for (RuntimeException failure : failures) {
            AssistantClient client = need -> {
                throw failure;
            };
            assertThat(recommend(client, "biblioteca").toString()).doesNotContain(SECRET);
            assertThatThrownBy(() -> new ExternalAssistant(client).propose("biblioteca"))
                    .isInstanceOfSatisfying(AssistantFailure.class,
                            thrown -> assertThat(thrown.getMessage()).doesNotContain(SECRET));
        }
        assertThat(logs.list).isNotEmpty();
        for (ILoggingEvent event : logs.list) {
            assertThat(event.getFormattedMessage()).doesNotContain(SECRET);
            assertThat(event.getThrowableProxy()).isNull();
        }
    }

    @Test
    void textTheProviderPutInItsAnswerIsNeverEchoedBack() {
        AssistantClient client = need -> new ProviderAnswer(List.of(SECRET, "biblioteca"), List.of(SECRET));
        var result = recommend(client, "libros");
        assertThat(result.toString()).doesNotContain(SECRET);
        assertThat(result.items()).extracting(SearchItem::name).containsExactly("Biblioteca");
    }

    @Test
    void everyItemOfAnAnswerComesFromThePublishedCatalog() {
        var catalog = READER.publishedCatalog(SPACE).orElseThrow();
        AssistantClient hostile = need -> new ProviderAnswer(
                Arrays.asList("biblioteca", null, "<script>", SECRET),
                Arrays.asList(UUID.randomUUID().toString(), LIBRARY.id().toString(), SECRET, null));
        assertThat(catalog).containsAll(recommend(hostile, "libros").items());
    }

    @Test
    void theProviderReceivesOnlyTheQueryAndNothingFromTheCatalogOrTheSpace() {
        var received = new ArrayList<String>();
        AssistantClient client = need -> {
            received.add(need);
            return new ProviderAnswer(List.of("biblioteca"), List.of());
        };
        recommend(client, "  donde puedo estudiar  ");
        assertThat(received).containsExactly("donde puedo estudiar");
        assertThat(received.getFirst()).doesNotContain(SPACE.toString()).doesNotContain(LIBRARY.id().toString())
                .doesNotContain("Biblioteca");
    }

    @Test
    void theResultHasExactlyTheFieldsOfTheContract() {
        var names = Arrays.stream(Recommendation.class.getRecordComponents()).map(RecordComponent::getName).toList();
        assertThat(names).containsExactly("mode", "fallbackReason", "items", "promotions");
    }
}
