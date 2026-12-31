package ec.navispace.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import ec.navispace.application.discovery.AssistantPort;
import ec.navispace.application.discovery.FallbackReason;
import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.RecommendCatalog;
import ec.navispace.application.discovery.RecommendationMode;
import ec.navispace.application.discovery.RecommendationRequest;
import ec.navispace.infrastructure.discovery.DisabledAssistant;
import ec.navispace.modules.discovery.api.DiscoveryQueries;
import ec.navispace.modules.spatial.api.PublishedNetwork;
import ec.navispace.modules.spatial.api.SpatialReader;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPlace;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPoint;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** The wiring is the only place that knows which assistant is in use. */
class DiscoveryConfigurationTest {
    private static final UUID SPACE = UUID.randomUUID();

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
            return SPACE.equals(spaceId)
                    ? Optional.of(List.of(new PublishedPlace(UUID.randomUUID(), "Biblioteca", null, "BIBLIOTECA",
                            null, false, null)))
                    : Optional.empty();
        }
    };

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withBean(SpatialReader.class, () -> SPATIAL)
            .withUserConfiguration(DiscoveryConfiguration.class);

    @Test
    void theDefaultAssistantIsTheDisabledOne() {
        context.run(loaded -> {
            assertThat(loaded).hasNotFailed();
            assertThat(loaded.getBean(AssistantPort.class)).isInstanceOf(DisabledAssistant.class);
        });
    }

    @Test
    void theExistingDiscoveryBeansStillExist() {
        context.run(loaded -> {
            assertThat(loaded).hasSingleBean(PublicDiscovery.class);
            assertThat(loaded).hasSingleBean(DiscoveryQueries.class);
            assertThat(loaded).hasSingleBean(PublicDiscovery.Reader.class);
        });
    }

    @Test
    void recommendationsWorkWithTheDefaultWiringByUsingConventionalSearch() {
        context.run(loaded -> {
            var result = loaded.getBean(RecommendCatalog.class)
                    .recommend(SPACE, RecommendationRequest.of("biblioteca", null)).orElseThrow();
            assertThat(result.mode()).isEqualTo(RecommendationMode.CONVENTIONAL);
            assertThat(result.fallbackReason()).isEqualTo(FallbackReason.AI_UNAVAILABLE);
            assertThat(result.items()).hasSize(1);
            assertThat(result.items().getFirst().name()).isEqualTo("Biblioteca");
        });
    }
}
