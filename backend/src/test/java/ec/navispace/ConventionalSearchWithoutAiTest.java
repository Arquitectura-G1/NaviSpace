package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;

import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.infrastructure.discovery.SpatialDiscoveryReader;
import ec.navispace.modules.spatial.api.PublishedNetwork;
import ec.navispace.modules.spatial.api.SpatialReader;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPlace;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPoint;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Conventional search needs the spatial contract only. There is no AI client anywhere in the wiring. */
class ConventionalSearchWithoutAiTest {
    private static final UUID SPACE = UUID.randomUUID();

    private static PublishedPlace place(String name, String category) {
        return new PublishedPlace(UUID.randomUUID(), name, null, category, null, false, null);
    }

    private static final List<PublishedPlace> PLACES = List.of(
            place("Laboratorio de Hidráulica", "LABORATORIO"),
            place("Biblioteca", "BIBLIOTECA"),
            place("Hidráulica avanzada", "LABORATORIO"),
            place("Hidráulica", "LABORATORIO"));

    private static final SpatialReader SPATIAL = new SpatialReader() {
        @Override
        public Optional<PublishedNetwork> network(UUID spaceId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<List<PublishedPoint>> selectablePoints(UUID spaceId) {
            return SPACE.equals(spaceId) ? Optional.of(List.of()) : Optional.empty();
        }

        @Override
        public Optional<List<PublishedPlace>> searchablePlaces(UUID spaceId) {
            return SPACE.equals(spaceId) ? Optional.of(PLACES) : Optional.empty();
        }
    };

    private static final PublicDiscovery DISCOVERY = new PublicDiscovery(new SpatialDiscoveryReader(SPATIAL));

    @Test
    void searchRanksExactPrefixAndSubstringIgnoringAccentsAndCase() {
        for (String query : List.of("hidraulica", "HIDRÁULICA")) {
            var page = DISCOVERY.search(SPACE, query, null, "PLACE", BigInteger.ZERO, 20).orElseThrow();
            assertThat(page.items()).extracting(SearchItem::name).containsExactly(
                    "Hidráulica", "Hidráulica avanzada", "Laboratorio de Hidráulica");
            assertThat(page.promotions()).isEmpty();
        }
    }

    @Test
    void categoryFilterWorksWithoutAnyAssistant() {
        var page = DISCOVERY.search(SPACE, null, "biblioteca", "PLACE", BigInteger.ZERO, 20).orElseThrow();
        assertThat(page.items()).extracting(SearchItem::name).containsExactly("Biblioteca");
    }

    @Test
    void hiddenSpaceStaysHidden() {
        assertThat(DISCOVERY.search(UUID.randomUUID(), "hidraulica", null, "PLACE", BigInteger.ZERO, 20)).isEmpty();
    }

    @Test
    void discoveryCanOnlyBeBuiltFromAReader() {
        var constructors = PublicDiscovery.class.getConstructors();
        assertThat(constructors).hasSize(1);
        assertThat(constructors[0].getParameterTypes()).containsExactly(PublicDiscovery.Reader.class);
    }
}
