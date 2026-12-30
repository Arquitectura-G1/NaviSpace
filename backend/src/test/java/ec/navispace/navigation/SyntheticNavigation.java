package ec.navispace.navigation;

import ec.navispace.modules.navigation.domain.model.NavigationGraph;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Compatibility;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.ConnectionType;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Direction;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.MobilityCondition;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Place;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Point;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Position;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Scope;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Segment;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Visibility;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

final class SyntheticNavigation {
    static final Visibility PUBLIC = new Visibility(true, true, false);
    static final MobilityCondition VERIFIED_STEP_FREE = new MobilityCondition(Compatibility.COMPATIBLE,
            true, LocalDate.of(2026, 12, 26));
    static final Scenario STANDARD = scenario(0);
    static final Scenario OTHER_SPACE = scenario(100);
    static final NavigationGraph DISCONNECTED = withSegments(OTHER_SPACE.graph(), OTHER_SPACE.ab(), OTHER_SPACE.ac());

    private SyntheticNavigation() {}

    static Scenario scenario(int offset) {
        Scope scope = new Scope(id(offset + 90), id(offset + 91));
        Place place = new Place(id(offset + 9), scope, null, PUBLIC, true);
        Point a = new Point(id(offset + 1), scope, null, null, new Position(0, 0), PUBLIC);
        Point b = new Point(id(offset + 2), scope, null, null, new Position(0.001, 0), PUBLIC);
        Point c = new Point(id(offset + 3), scope, null, null, new Position(0, 0.001), PUBLIC);
        Point d = new Point(id(offset + 4), scope, null, place.id(), new Position(0.001, 0.001), PUBLIC);
        Segment ab = segment(id(offset + 11), a, b, 20_000);
        Segment bd = new Segment(id(offset + 12), scope, b.id(), d.id(), Direction.FORWARD, ConnectionType.STAIRS,
                30_000, List.of(b.position(), d.position()), PUBLIC, true, true, false, false,
                new MobilityCondition(Compatibility.INCOMPATIBLE, false, null));
        Segment ac = segment(id(offset + 13), a, c, 35_000);
        Segment cd = segment(id(offset + 14), c, d, 25_000);
        return new Scenario(new NavigationGraph(scope, PUBLIC, List.of(a, b, c, d), List.of(place),
                List.of(ab, bd, ac, cd)), a, b, c, d, place, ab, bd, ac, cd);
    }

    static Segment segment(UUID id, Point from, Point to, long length) {
        return new Segment(id, from.scope(), from.id(), to.id(), Direction.FORWARD, ConnectionType.PATH,
                length, List.of(from.position(), to.position()), PUBLIC, true, true, false, false, VERIFIED_STEP_FREE);
    }

    static NavigationGraph withSegments(NavigationGraph graph, Segment... segments) {
        return new NavigationGraph(graph.scope(), graph.visibility(), graph.points(), graph.places(), List.of(segments));
    }

    static UUID id(int suffix) {
        return UUID.fromString("15000000-0000-4000-8000-%012d".formatted(suffix));
    }

    record Scenario(NavigationGraph graph, Point a, Point b, Point c, Point d, Place destination,
                    Segment ab, Segment bd, Segment ac, Segment cd) {}
}
