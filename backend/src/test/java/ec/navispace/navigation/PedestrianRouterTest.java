package ec.navispace.navigation;

import static ec.navispace.navigation.SyntheticNavigation.OTHER_SPACE;
import static ec.navispace.navigation.SyntheticNavigation.PUBLIC;
import static ec.navispace.navigation.SyntheticNavigation.STANDARD;
import static ec.navispace.navigation.SyntheticNavigation.VERIFIED_STEP_FREE;
import static ec.navispace.navigation.SyntheticNavigation.id;
import static ec.navispace.navigation.SyntheticNavigation.segment;
import static ec.navispace.navigation.SyntheticNavigation.withSegments;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.modules.navigation.domain.model.NavigationGraph;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Compatibility;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.ConnectionType;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Direction;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.MobilityCondition;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Place;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Point;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Scope;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Segment;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Visibility;
import ec.navispace.modules.navigation.domain.service.PedestrianRouter;
import ec.navispace.modules.navigation.domain.service.PedestrianRouter.Journey;
import ec.navispace.modules.navigation.domain.service.PedestrianRouter.Status;
import ec.navispace.modules.navigation.domain.service.PedestrianRouter.Traversal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PedestrianRouterTest {
    private final PedestrianRouter router = new PedestrianRouter();

    @Test
    void findsTheFiftyMeterRoute() {
        Journey route = route(STANDARD.graph(), false);
        assertThat(route.status()).isEqualTo(Status.ROUTE_FOUND);
        assertThat(route.distanceMillimeters()).isEqualTo(50_000L);
        assertThat(route.destinationAccess()).isEqualTo(STANDARD.d());
        assertThat(route.traversals()).extracting(Traversal::segment).containsExactly(STANDARD.ab(), STANDARD.bd());
    }

    @Test
    void stepFreeUsesTheSixtyMeterVerifiedAlternative() {
        Journey route = route(STANDARD.graph(), true);
        assertThat(route.distanceMillimeters()).isEqualTo(60_000L);
        assertThat(route.traversals()).extracting(Traversal::segment).containsExactly(STANDARD.ac(), STANDARD.cd());
    }

    @Test
    void disconnectedAccessRemainsAValidDestination() {
        Journey route = route(withSegments(STANDARD.graph(), STANDARD.ab(), STANDARD.ac()), false);
        assertThat(route.status()).isEqualTo(Status.NO_ROUTE);
        assertThat(route.distanceMillimeters()).isNull();
        assertThat(route.destinationAccess()).isNull();
        assertThat(route.traversals()).isEmpty();
    }

    @Test
    void reportsZeroDistanceWhenOriginIsAValidAccess() {
        Journey route = router.calculate(STANDARD.graph(), STANDARD.d().id(), STANDARD.destination().id(), true);
        assertThat(route.status()).isEqualTo(Status.ALREADY_AT_DESTINATION);
        assertThat(route.distanceMillimeters()).isZero();
        assertThat(route.destinationAccess()).isEqualTo(STANDARD.d());
        assertThat(route.traversals()).isEmpty();
    }

    @Test
    void filtersBlockedRestrictedUnpublishedUnavailableDisabledAndUnverifiedSegments() {
        Segment ab = STANDARD.ab();
        List<Segment> unusable = List.of(
                variant(ab, PUBLIC, true, true, true, false, VERIFIED_STEP_FREE),
                variant(ab, PUBLIC, true, true, false, true, VERIFIED_STEP_FREE),
                variant(ab, new Visibility(false, true, false), true, true, false, false, VERIFIED_STEP_FREE),
                variant(ab, new Visibility(true, false, false), true, true, false, false, VERIFIED_STEP_FREE),
                variant(ab, new Visibility(true, true, true), true, true, false, false, VERIFIED_STEP_FREE),
                variant(ab, PUBLIC, false, true, false, false, VERIFIED_STEP_FREE),
                variant(ab, PUBLIC, true, false, false, false, VERIFIED_STEP_FREE));
        for (Segment bad : unusable) {
            var graph = withSegments(STANDARD.graph(), bad, STANDARD.bd(), STANDARD.ac(), STANDARD.cd());
            assertThat(route(graph, false).traversals()).extracting(Traversal::segment)
                    .containsExactly(STANDARD.ac(), STANDARD.cd());
        }
    }

    @Test
    void stepFreeExcludesUnknownMissingOrUnverifiedCompatibility() {
        Segment ac = STANDARD.ac();
        for (MobilityCondition condition : List.of(
                new MobilityCondition(Compatibility.UNKNOWN, false, null),
                new MobilityCondition(Compatibility.COMPATIBLE, true, null),
                new MobilityCondition(Compatibility.COMPATIBLE, false, VERIFIED_STEP_FREE.verifiedAt()))) {
            Segment candidate = variant(ac, PUBLIC, true, true, false, false, condition);
            assertThat(route(withSegments(STANDARD.graph(), candidate, STANDARD.cd()), true).status())
                    .isEqualTo(Status.NO_ROUTE);
        }
        Segment missing = variant(ac, PUBLIC, true, true, false, false, null);
        assertThat(route(withSegments(STANDARD.graph(), missing, STANDARD.cd()), true).status())
                .isEqualTo(Status.NO_ROUTE);
        assertThat(route(withSegments(STANDARD.graph(), missing, STANDARD.cd()), false).distanceMillimeters())
                .isEqualTo(60_000L);
    }

    @Test
    void respectsDirectionAndReversesRecordedGeometryWhenTraversingBackwards() {
        Place place = STANDARD.destination();
        Point access = linked(STANDARD.a(), place);
        Point origin = new Point(STANDARD.d().id(), STANDARD.d().scope(), null, null, STANDARD.d().position(), PUBLIC);
        Segment forward = segment(id(16), access, origin, 1_234);
        NavigationGraph graph = new NavigationGraph(access.scope(), PUBLIC, List.of(access, origin), List.of(place), List.of(forward));
        assertThat(router.calculate(graph, origin.id(), place.id(), false).status()).isEqualTo(Status.NO_ROUTE);

        for (Direction direction : List.of(Direction.REVERSE, Direction.BIDIRECTIONAL)) {
            Segment reversible = new Segment(forward.id(), forward.scope(), forward.fromPointId(), forward.toPointId(),
                    direction, ConnectionType.PATH, forward.lengthMillimeters(), forward.geometry(), PUBLIC,
                    true, true, false, false, VERIFIED_STEP_FREE);
            Journey result = router.calculate(withSegments(graph, reversible), origin.id(), place.id(), false);
            assertThat(result.distanceMillimeters()).isEqualTo(1_234L);
            assertThat(result.traversals()).singleElement().satisfies(step -> {
                assertThat(step.from()).isEqualTo(origin);
                assertThat(step.to()).isEqualTo(access);
                assertThat(step.geometry()).containsExactly(origin.position(), access.position());
            });
        }
    }

    @Test
    void choosesTheReachableAccessWithTheLowestCost() {
        Point access = linked(STANDARD.c(), STANDARD.destination());
        NavigationGraph graph = new NavigationGraph(STANDARD.graph().scope(), PUBLIC,
                List.of(STANDARD.a(), STANDARD.b(), access, STANDARD.d()), STANDARD.graph().places(), STANDARD.graph().segments());
        assertThat(route(graph, false).destinationAccess()).isEqualTo(access);
        assertThat(route(graph, false).distanceMillimeters()).isEqualTo(35_000L);

        Segment toD = segment(id(15), STANDARD.a(), STANDARD.d(), 35_000);
        assertThat(route(withSegments(graph, toD, STANDARD.ac()), false).destinationAccess()).isEqualTo(access);
    }

    @Test
    void tiesUseCanonicalUuidOrderAndPreserveTheFirstPredecessorAndParallelSegment() {
        Point b = STANDARD.b();
        Point c = new Point(UUID.fromString("85000000-0000-4000-8000-000000000003"), STANDARD.c().scope(),
                null, null, STANDARD.c().position(), PUBLIC);
        Segment ab = segment(id(17), STANDARD.a(), b, 25_000);
        Segment parallel = segment(id(18), STANDARD.a(), b, 25_000);
        Segment ac = segment(id(19), STANDARD.a(), c, 25_000);
        Segment bd = segment(id(20), b, STANDARD.d(), 25_000);
        Segment cd = segment(id(21), c, STANDARD.d(), 25_000);
        List<Point> points = List.of(STANDARD.a(), b, c, STANDARD.d());
        List<Segment> segments = List.of(cd, ac, parallel, ab, bd);
        for (NavigationGraph graph : List.of(
                new NavigationGraph(STANDARD.graph().scope(), PUBLIC, points, STANDARD.graph().places(), segments),
                new NavigationGraph(STANDARD.graph().scope(), PUBLIC, points.reversed(), STANDARD.graph().places(), segments.reversed()))) {
            assertThat(route(graph, false).traversals()).extracting(Traversal::segment).containsExactly(ab, bd);
        }
    }

    @Test
    void rejectsForeignOrHiddenSelectionsAndIgnoresForeignSegments() {
        Scope sameSpaceOtherOrganization = new Scope(OTHER_SPACE.graph().scope().organizationId(), STANDARD.graph().scope().spaceId());
        Point foreignOrigin = new Point(OTHER_SPACE.a().id(), sameSpaceOtherOrganization, null, null,
                OTHER_SPACE.a().position(), PUBLIC);
        List<Point> points = new ArrayList<>(STANDARD.graph().points());
        points.add(foreignOrigin);
        points.add(OTHER_SPACE.a());
        Segment foreignShortcut = new Segment(id(22), sameSpaceOtherOrganization, STANDARD.a().id(), STANDARD.d().id(),
                Direction.FORWARD, ConnectionType.PATH, 100, List.of(), PUBLIC, true, true, false, false, VERIFIED_STEP_FREE);
        NavigationGraph graph = new NavigationGraph(STANDARD.graph().scope(), PUBLIC, points, STANDARD.graph().places(),
                List.of(foreignShortcut, STANDARD.ab(), STANDARD.bd()));
        for (UUID origin : List.of(foreignOrigin.id(), OTHER_SPACE.a().id())) {
            assertThatThrownBy(() -> router.calculate(graph, origin, STANDARD.destination().id(), false))
                    .isInstanceOf(PedestrianRouter.InvalidSelection.class);
        }
        assertThatThrownBy(() -> router.calculate(graph, STANDARD.a().id(), OTHER_SPACE.destination().id(), false))
                .isInstanceOf(PedestrianRouter.InvalidSelection.class);
        assertThat(route(graph, false).distanceMillimeters()).isEqualTo(50_000L);

        Place hidden = new Place(STANDARD.destination().id(), graph.scope(), null, new Visibility(true, true, true), true);
        NavigationGraph hiddenGraph = new NavigationGraph(graph.scope(), PUBLIC, points, List.of(hidden), graph.segments());
        assertThatThrownBy(() -> route(hiddenGraph, false)).isInstanceOf(PedestrianRouter.InvalidSelection.class);
    }

    @Test
    void aGroundLevelAccessDoesNotSelectAnIndoorDestination() {
        Place indoor = new Place(STANDARD.destination().id(), STANDARD.graph().scope(), id(91), PUBLIC, true);
        NavigationGraph graph = new NavigationGraph(STANDARD.graph().scope(), PUBLIC, STANDARD.graph().points(),
                List.of(indoor), STANDARD.graph().segments());
        assertThatThrownBy(() -> route(graph, false)).isInstanceOf(PedestrianRouter.InvalidSelection.class);
    }

    private Journey route(NavigationGraph graph, boolean requiresStepFree) {
        return router.calculate(graph, STANDARD.a().id(), STANDARD.destination().id(), requiresStepFree);
    }

    private static Point linked(Point point, Place place) {
        return new Point(point.id(), point.scope(), point.floorId(), place.id(), point.position(), point.visibility());
    }

    private static Segment variant(Segment original, Visibility visibility, boolean enabled, boolean verified,
                                   boolean blocked, boolean restricted, MobilityCondition mobility) {
        return new Segment(original.id(), original.scope(), original.fromPointId(), original.toPointId(), original.direction(),
                original.connectionType(), original.lengthMillimeters(), original.geometry(), visibility, enabled, verified,
                blocked, restricted, mobility);
    }
}
