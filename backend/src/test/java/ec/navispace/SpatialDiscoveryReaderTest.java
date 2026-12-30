package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import ec.navispace.infrastructure.discovery.SpatialDiscoveryReader;
import ec.navispace.modules.spatial.api.PublishedNetwork;
import ec.navispace.modules.spatial.api.PublishedNetwork.Position;
import ec.navispace.modules.spatial.api.SpatialReader;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPlace;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPoint;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class SpatialDiscoveryReaderTest {
    private static final UUID SPACE = UUID.randomUUID();
    private static final UUID FLOOR = UUID.randomUUID();
    private static final UUID PLACE = UUID.randomUUID();
    private static final UUID POINT = UUID.randomUUID();

    /** Only the public space SPACE exists. Any other space is hidden or unknown. */
    private record FakeSpatial(List<PublishedPoint> points, List<PublishedPlace> places,
                               RuntimeException failure) implements SpatialReader {
        @Override
        public Optional<PublishedNetwork> network(UUID spaceId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<List<PublishedPoint>> selectablePoints(UUID spaceId) {
            return answer(spaceId, points);
        }

        @Override
        public Optional<List<PublishedPlace>> searchablePlaces(UUID spaceId) {
            return answer(spaceId, places);
        }

        private <T> Optional<List<T>> answer(UUID spaceId, List<T> items) {
            if (failure != null) throw failure;
            return SPACE.equals(spaceId) ? Optional.of(items) : Optional.empty();
        }
    }

    private static SpatialDiscoveryReader reader(List<PublishedPoint> points, List<PublishedPlace> places) {
        return new SpatialDiscoveryReader(new FakeSpatial(points, places, null));
    }

    @Test
    void pointsKeepCoordinatesFloorAndPlace() {
        var reader = reader(List.of(
                new PublishedPoint(POINT, null, new Position(-78.5, -0.2), FLOOR, PLACE)), List.of());
        var points = reader.selectablePoints(SPACE).orElseThrow();
        assertThat(points).hasSize(1);
        var point = points.getFirst();
        assertThat(point.id()).isEqualTo(POINT);
        assertThat(point.name()).isNull();
        assertThat(point.location().type()).isEqualTo("Point");
        assertThat(point.location().coordinates()).containsExactly(-78.5, -0.2);
        assertThat(point.floorId()).isEqualTo(FLOOR);
        assertThat(point.placeId()).isEqualTo(PLACE);
    }

    @Test
    void placesBecomePlaceItemsWithTheirOwnIdAsDestination() {
        var reader = reader(List.of(), List.of(
                new PublishedPlace(PLACE, "Laboratorio de Hidraulica", null, "LABORATORIO", FLOOR, true, null)));
        SearchItem item = reader.publishedCatalog(SPACE).orElseThrow().getFirst();
        assertThat(item.kind()).isEqualTo(Kind.PLACE);
        assertThat(item.id()).isEqualTo(PLACE);
        assertThat(item.placeId()).isEqualTo(PLACE);
        assertThat(item.name()).isEqualTo("Laboratorio de Hidraulica");
        assertThat(item.code()).isNull();
        assertThat(item.category()).isEqualTo("LABORATORIO");
        assertThat(item.floorId()).isEqualTo(FLOOR);
        assertThat(item.navigable()).isTrue();
        assertThat(item.location()).isNull();
    }

    @Test
    void hiddenSpaceReturnsEmptyForBothQueries() {
        var reader = reader(List.of(), List.of());
        UUID hidden = UUID.randomUUID();
        assertThat(reader.selectablePoints(hidden)).isEmpty();
        assertThat(reader.publishedCatalog(hidden)).isEmpty();
    }

    @Test
    void publicSpaceWithoutResultsReturnsAnEmptyList() {
        var reader = reader(List.of(), List.of());
        assertThat(reader.selectablePoints(SPACE)).contains(List.of());
        assertThat(reader.publishedCatalog(SPACE)).contains(List.of());
    }

    @Test
    void failuresOfTheContractPropagateUnwrapped() {
        var failure = new DataAccessResourceFailureException("catalog down");
        var reader = new SpatialDiscoveryReader(new FakeSpatial(List.of(), List.of(), failure));
        assertThatThrownBy(() -> reader.selectablePoints(SPACE)).isSameAs(failure);
        assertThatThrownBy(() -> reader.publishedCatalog(SPACE)).isSameAs(failure);
    }
}
