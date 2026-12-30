package ec.navispace.cu02;

import ec.navispace.cu02.Scenario.*;
import ec.navispace.domain.navigation.model.NavigationGraph;
import ec.navispace.domain.navigation.model.NavigationGraph.*;
import ec.navispace.domain.navigation.service.PedestrianRouter;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Maps the isolated fixture to the production router without reimplementing routing rules. */
record ProductionRoute(NetworkReader reader) implements RouteProbe {
    private static final Visibility PUBLIC = new Visibility(true, true, false);

    @Override
    public Outcome calculate(Scenario request) {
        Snapshot data = reader.read(request.space(), request.place());
        if (data == null) return invalid();
        Scope scope = new Scope(Cu02ComparisonTest.id(100), request.space());
        var points = data.points().stream().map(id -> new Point(id, scope, null,
                data.accesses().contains(id) ? request.place() : null, position(id), PUBLIC)).toList();
        var destination = new Place(request.place(), scope, null, PUBLIC, true);
        var segments = data.edges().stream().map(e -> segment(scope, e)).toList();
        var graph = new NavigationGraph(scope, PUBLIC, points, List.of(destination), segments);
        try {
            var result = new PedestrianRouter().calculate(graph, request.origin(), request.place(), request.stepFree());
            return new Outcome(200, result.status().name(),
                    result.destinationAccess() == null ? null : result.destinationAccess().id(),
                    result.distanceMillimeters(),
                    result.traversals().stream().map(t -> t.segment().id()).toList());
        } catch (PedestrianRouter.InvalidSelection ex) {
            return invalid();
        }
    }

    private static Outcome invalid() {
        return new Outcome(422, "INVALID_ROUTE_SELECTION", null, null, List.of());
    }

    // Synthetic positions only. Route costs come from the fixture in millimetres.
    private static Position position(UUID point) {
        return new Position((point.getLeastSignificantBits() & 255) / 10000.0, 0);
    }

    private static Segment segment(Scope scope, Edge edge) {
        boolean known = edge.mobility() != Mobility.UNKNOWN;
        var condition = new MobilityCondition(Compatibility.valueOf(edge.mobility().name()), known,
                known ? LocalDate.of(2026, 12, 1) : null);
        return new Segment(edge.id(), scope, edge.from(), edge.to(), Direction.FORWARD, ConnectionType.PATH,
                edge.millimetres(), List.of(position(edge.from()), position(edge.to())), PUBLIC, edge.enabled(),
                edge.verified(), edge.blocked(), edge.restricted(), condition);
    }
}
