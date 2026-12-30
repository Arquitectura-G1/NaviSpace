package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.Point;
import ec.navispace.application.discovery.PublicDiscovery.PointSummary;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.application.discovery.PublicDiscoveryQueries;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import ec.navispace.modules.discovery.api.DiscoveryQueries;
import ec.navispace.modules.discovery.api.DiscoveryQueries.FoundPlace;
import ec.navispace.modules.discovery.api.DiscoveryQueries.Location;
import ec.navispace.modules.discovery.api.DiscoveryQueries.SelectablePoint;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PublicDiscoveryQueriesTest {
    private static final UUID SPACE = UUID.randomUUID();
    private static final UUID FLOOR = UUID.randomUUID();
    private static final UUID LAB = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();
    private static final Point LOCATION = new Point("Point", List.of(-78.5, -0.2));
    private static final PointSummary DOOR = new PointSummary(UUID.randomUUID(), "Acceso al laboratorio",
            LOCATION, FLOOR, LAB);
    private static final SearchItem LAB_ITEM = new SearchItem(Kind.PLACE, LAB, "Laboratorio de Hidráulica",
            "lab-hidraulica", "LABORATORIO", LAB, FLOOR, true, LOCATION);
    private static final SearchItem OTHER_ITEM = new SearchItem(Kind.PLACE, OTHER, "Hidráulica avanzada",
            null, "LABORATORIO", OTHER, null, false, null);

    private static final DiscoveryQueries QUERIES = new PublicDiscoveryQueries(
            new PublicDiscovery(new PublicDiscovery.Reader() {
                @Override
                public Optional<List<PointSummary>> selectablePoints(UUID spaceId) {
                    return SPACE.equals(spaceId) ? Optional.of(List.of(DOOR)) : Optional.empty();
                }

                @Override
                public Optional<List<SearchItem>> publishedCatalog(UUID spaceId) {
                    return SPACE.equals(spaceId) ? Optional.of(List.of(LAB_ITEM, OTHER_ITEM)) : Optional.empty();
                }
            }));

    @Test
    void selectablePointKeepsLocationFloorAndPlace() {
        assertThat(QUERIES.selectablePoint(SPACE, DOOR.id())).contains(
                new SelectablePoint(DOOR.id(), "Acceso al laboratorio", new Location(-78.5, -0.2), FLOOR, LAB));
    }

    @Test
    void unknownPointOrHiddenSpaceGivesNothing() {
        assertThat(QUERIES.selectablePoint(SPACE, UUID.randomUUID())).isEmpty();
        assertThat(QUERIES.selectablePoint(UUID.randomUUID(), DOOR.id())).isEmpty();
    }

    @Test
    void searchPlacesReturnsRankedPlacesAndRespectsTheLimit() {
        assertThat(QUERIES.searchPlaces(SPACE, "hidraulica", 10).orElseThrow()).containsExactly(
                new FoundPlace(OTHER, "Hidráulica avanzada", null, "LABORATORIO", null, false, null),
                new FoundPlace(LAB, "Laboratorio de Hidráulica", "lab-hidraulica", "LABORATORIO", FLOOR, true,
                        new Location(-78.5, -0.2)));
        assertThat(QUERIES.searchPlaces(SPACE, "hidraulica", 1).orElseThrow()).hasSize(1);
    }

    @Test
    void hiddenSpaceDiffersFromPublicSpaceWithoutMatches() {
        assertThat(QUERIES.searchPlaces(UUID.randomUUID(), "hidraulica", 10)).isEmpty();
        assertThat(QUERIES.searchPlaces(SPACE, "inexistente", 10)).contains(List.of());
    }

    @Test
    void invalidTextOrLimitIsRejected() {
        assertThatThrownBy(() -> QUERIES.searchPlaces(SPACE, null, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QUERIES.searchPlaces(SPACE, "   ", 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QUERIES.searchPlaces(SPACE, "lab", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QUERIES.searchPlaces(SPACE, "lab", 101)).isInstanceOf(IllegalArgumentException.class);
    }
}
