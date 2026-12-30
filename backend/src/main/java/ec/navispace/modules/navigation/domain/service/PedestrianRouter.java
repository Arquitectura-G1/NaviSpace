package ec.navispace.modules.navigation.domain.service;

import ec.navispace.modules.navigation.domain.model.NavigationGraph;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Direction;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Place;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Point;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Position;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Segment;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class PedestrianRouter {
    private static final Comparator<UUID> UUID_ORDER = Comparator.comparing(UUID::toString);
    private static final Comparator<Visit> VISIT_ORDER = Comparator.comparingLong(Visit::distance)
            .thenComparing(Visit::pointId, UUID_ORDER);
    private static final Comparator<Traversal> TRAVERSAL_ORDER = Comparator
            .comparing((Traversal traversal) -> traversal.segment().id(), UUID_ORDER)
            .thenComparing(Traversal::reversed);

    public Journey calculate(NavigationGraph graph, UUID originId, UUID placeId, boolean requiresStepFree) {
        Map<UUID, Place> places = graph.places().stream()
                .filter(place -> graph.scope().equals(place.scope()) && place.visibility().isPublic())
                .collect(Collectors.toMap(Place::id, Function.identity()));
        Map<UUID, Point> points = graph.points().stream()
                .filter(point -> graph.scope().equals(point.scope()) && point.visibility().isPublic())
                .filter(point -> point.placeId() == null || places.containsKey(point.placeId()))
                .collect(Collectors.toMap(Point::id, Function.identity()));

        Point origin = points.get(originId);
        Place destination = places.get(placeId);
        if (origin == null || destination == null || !destination.navigationEnabled()) {
            throw new InvalidSelection();
        }
        Set<UUID> accesses = points.values().stream()
                .filter(point -> placeId.equals(point.placeId()) && Objects.equals(destination.floorId(), point.floorId()))
                .map(Point::id).collect(Collectors.toUnmodifiableSet());
        if (accesses.isEmpty()) {
            throw new InvalidSelection();
        }
        if (accesses.contains(originId)) {
            return new Journey(Status.ALREADY_AT_DESTINATION, origin, 0L, List.of());
        }

        return shortestPath(originId, accesses, adjacency(graph, points, requiresStepFree));
    }

    private Map<UUID, List<Traversal>> adjacency(NavigationGraph graph, Map<UUID, Point> points,
                                                  boolean requiresStepFree) {
        Map<UUID, List<Traversal>> outgoing = new HashMap<>();
        for (Segment segment : graph.segments()) {
            Point from = points.get(segment.fromPointId());
            Point to = points.get(segment.toPointId());
            if (from == null || to == null || !graph.scope().equals(segment.scope())
                    || !segment.isTraversable(requiresStepFree)) {
                continue;
            }
            if (segment.direction() != Direction.REVERSE) {
                outgoing.computeIfAbsent(from.id(), key -> new ArrayList<>())
                        .add(new Traversal(segment, from, to, false));
            }
            if (segment.direction() != Direction.FORWARD) {
                outgoing.computeIfAbsent(to.id(), key -> new ArrayList<>())
                        .add(new Traversal(segment, to, from, true));
            }
        }
        outgoing.values().forEach(traversals -> traversals.sort(TRAVERSAL_ORDER));
        return outgoing;
    }

    private Journey shortestPath(UUID originId, Set<UUID> accesses, Map<UUID, List<Traversal>> outgoing) {
        var queue = new PriorityQueue<>(VISIT_ORDER);
        Map<UUID, Long> distances = new HashMap<>();
        Map<UUID, Traversal> predecessors = new HashMap<>();
        distances.put(originId, 0L);
        queue.add(new Visit(originId, 0L));

        while (!queue.isEmpty()) {
            Visit visit = queue.remove();
            if (visit.distance() != distances.get(visit.pointId())) {
                continue;
            }
            if (accesses.contains(visit.pointId())) {
                return reconstruct(visit, predecessors);
            }
            for (Traversal traversal : outgoing.getOrDefault(visit.pointId(), List.of())) {
                UUID next = traversal.to().id();
                long candidate = Math.addExact(visit.distance(), traversal.segment().lengthMillimeters());
                Long previous = distances.get(next);
                // Strict improvement preserves the first predecessor at equal distance.
                if (previous == null || candidate < previous) {
                    distances.put(next, candidate);
                    predecessors.put(next, traversal);
                    queue.add(new Visit(next, candidate));
                }
            }
        }
        return new Journey(Status.NO_ROUTE, null, null, List.of());
    }

    private Journey reconstruct(Visit target, Map<UUID, Traversal> predecessors) {
        List<Traversal> path = new ArrayList<>();
        for (Traversal step = predecessors.get(target.pointId()); step != null; step = predecessors.get(step.from().id())) {
            path.add(step);
        }
        return new Journey(Status.ROUTE_FOUND, path.getFirst().to(), target.distance(), path.reversed());
    }

    private record Visit(UUID pointId, long distance) {}

    public enum Status { ROUTE_FOUND, ALREADY_AT_DESTINATION, NO_ROUTE }

    public record Journey(Status status, Point destinationAccess, Long distanceMillimeters, List<Traversal> traversals) {
        public Journey {
            traversals = List.copyOf(traversals);
        }
    }

    public record Traversal(Segment segment, Point from, Point to, boolean reversed) {
        public List<Position> geometry() {
            return reversed ? segment.geometry().reversed() : segment.geometry();
        }
    }

    public static final class InvalidSelection extends RuntimeException {}
}
