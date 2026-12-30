package ec.navispace.navigation;

import static ec.navispace.modules.spatial.api.PublishedNetwork.Compatibility.COMPATIBLE;
import static ec.navispace.navigation.SyntheticNavigation.id;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import ec.navispace.modules.navigation.api.NavigationQueries;
import ec.navispace.modules.navigation.api.NavigationQueries.Failure;
import ec.navispace.modules.navigation.api.NavigationQueries.FailureKind;
import ec.navispace.modules.navigation.api.RouteResult;
import ec.navispace.modules.navigation.application.RouteCalculation;
import ec.navispace.modules.navigation.domain.service.PedestrianRouter;
import ec.navispace.modules.navigation.infrastructure.SpatialNavigationGraphRepository;
import ec.navispace.modules.spatial.api.PublishedNetwork;
import ec.navispace.modules.spatial.api.PublishedNetwork.MobilityRestriction;
import ec.navispace.modules.spatial.api.PublishedNetwork.Place;
import ec.navispace.modules.spatial.api.PublishedNetwork.Point;
import ec.navispace.modules.spatial.api.PublishedNetwork.Position;
import ec.navispace.modules.spatial.api.PublishedNetwork.Segment;
import ec.navispace.modules.spatial.api.SpatialReader;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SpatialNavigationGraphRepositoryTest {
    private static final UUID SPACE = id(91);
    private static final Point A = new Point(id(1), id(70), id(8), new Position(-78.5, -0.2));
    private static final Point B = new Point(id(2), id(70), null, new Position(-78.501, -0.2));
    private static final Point C = new Point(id(3), id(70), id(9), new Position(-78.501, -0.201));
    private static final LocalDate DATE = LocalDate.of(2026, 1, 1);
    private static final MobilityRestriction VERIFIED = new MobilityRestriction("STEP_FREE", COMPATIBLE, true, DATE);
    private final SpatialReader spatial = mock(SpatialReader.class);
    private final NavigationQueries routes = new RouteCalculation(
            new SpatialNavigationGraphRepository(spatial), new PedestrianRouter(), Clock.systemUTC());

    @Test
    void recalculatesUsingOnePublishedNetworkPerRequestWhenTheCorridorCloses() {
        var ab = new Segment(id(11), A.id(), B.id(), false, "PATH", 20_000, List.of(), List.of(VERIFIED));
        var bc = new Segment(id(12), B.id(), C.id(), false, "PATH", 25_000, List.of(), List.of(VERIFIED));
        when(spatial.network(SPACE)).thenReturn(network(ab, bc, corridor())).thenReturn(network(ab, bc));

        var shortcut = routes.calculate(SPACE, A.id(), C.accessPlaceId(), false);
        assertThat(shortcut.distanceMeters()).isEqualByComparingTo("30.125");
        assertThat(shortcut.segments()).containsExactly(new RouteResult.Segment(
                id(13), A.id(), C.id(), A.floorId(), C.floorId(), "CORRIDOR", shortcut.distanceMeters()));
        assertThat(shortcut.geometry().features().get(1).geometry()).isEqualTo(
                new RouteResult.LineGeometry(List.of(List.of(-78.5, -0.2), List.of(-78.501, -0.201))));

        var detour = routes.calculate(SPACE, A.id(), C.accessPlaceId(), false);
        assertThat(detour.segments()).extracting(RouteResult.Segment::segmentId).containsExactly(ab.id(), bc.id());
        assertThat(detour.distanceMeters()).isEqualByComparingTo("45");
        verify(spatial, times(2)).network(SPACE);
        verifyNoMoreInteractions(spatial);
    }

    @Test
    void neverReversesAOneWayPath() {
        var path = new Segment(id(14), C.id(), A.id(), false, "PATH", 10_000, List.of(), List.of());
        when(spatial.network(SPACE)).thenReturn(network(path));
        assertThat(routes.calculate(SPACE, A.id(), C.accessPlaceId(), false).status()).isEqualTo("NO_ROUTE");
        assertThat(routes.calculate(SPACE, C.id(), A.accessPlaceId(), false).status()).isEqualTo("ROUTE_FOUND");
    }

    @Test
    void stepFreeRequiresUnambiguousDatedEvidenceForThatCode() {
        var other = new MobilityRestriction("OTHER", COMPATIBLE, true, DATE);
        var undated = new MobilityRestriction("STEP_FREE", COMPATIBLE, true, null);
        var unverified = new MobilityRestriction("STEP_FREE", COMPATIBLE, false, DATE);
        for (var segment : List.of(corridor(), corridor(other), corridor(undated), corridor(unverified),
                corridor(VERIFIED, unverified))) {
            when(spatial.network(SPACE)).thenReturn(network(segment));
            assertThat(routes.calculate(SPACE, A.id(), C.accessPlaceId(), true).status()).isEqualTo("NO_ROUTE");
        }
        when(spatial.network(SPACE)).thenReturn(network(corridor(other, VERIFIED)));
        assertThat(routes.calculate(SPACE, A.id(), C.accessPlaceId(), true).status()).isEqualTo("ROUTE_FOUND");
    }

    @Test
    void distinguishesHiddenSpaceEmptyNetworkAndUnavailableReader() {
        when(spatial.network(SPACE)).thenReturn(Optional.empty())
                .thenReturn(Optional.of(new PublishedNetwork(id(90), id(92), List.of(), List.of(), List.of())))
                .thenReturn(Optional.of(new PublishedNetwork(id(90), SPACE, List.of(), List.of(), List.of())))
                .thenThrow(new IllegalStateException("Reader unavailable"));
        for (var kind : List.of(FailureKind.SPACE_NOT_FOUND, FailureKind.SPACE_NOT_FOUND,
                FailureKind.INVALID_SELECTION, FailureKind.UNAVAILABLE)) {
            assertThatThrownBy(() -> routes.calculate(SPACE, A.id(), C.accessPlaceId(), false))
                    .isInstanceOfSatisfying(Failure.class, failure -> assertThat(failure.kind()).isEqualTo(kind));
        }
    }

    private static Segment corridor(MobilityRestriction... restrictions) {
        return new Segment(id(13), C.id(), A.id(), true, "CORRIDOR", 30_125,
                List.of(C.position(), A.position()), List.of(restrictions));
    }

    private static Optional<PublishedNetwork> network(Segment... segments) {
        return Optional.of(new PublishedNetwork(id(90), SPACE, List.of(A, B, C),
                List.of(new Place(A.accessPlaceId(), A.floorId(), true), new Place(C.accessPlaceId(), C.floorId(), true)),
                List.of(segments)));
    }
}
