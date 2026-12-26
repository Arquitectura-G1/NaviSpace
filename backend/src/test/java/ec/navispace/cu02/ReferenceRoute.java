package ec.navispace.cu02;

import ec.navispace.cu02.Scenario.*;
import java.util.*;

/** Small synthetic graphs only. Keeps the comparison independent of database and HTTP. */
record ReferenceRoute(NetworkReader reader) implements RouteProbe {
    private record Visit(UUID point, long cost) {}

    @Override
    public Outcome calculate(Scenario request) {
        Snapshot graph = reader.read(request.space(), request.place());
        if (graph == null || !graph.points().contains(request.origin()) || graph.accesses().isEmpty()) {
            return new Outcome(422, "INVALID_SELECTION", null, null, List.of());
        }
        if (graph.accesses().contains(request.origin())) {
            return new Outcome(200, "ALREADY_AT_DESTINATION", request.origin(), 0L, List.of());
        }
        var outbound = new HashMap<UUID, List<Edge>>();
        for (var edge : graph.edges()) {
            if (edge.usable(request.stepFree()) && graph.points().contains(edge.from())
                    && graph.points().contains(edge.to())) {
                outbound.computeIfAbsent(edge.from(), key -> new ArrayList<>()).add(edge);
            }
        }
        outbound.values().forEach(edges -> edges.sort(Comparator.comparing(e -> e.id().toString())));
        var queue = new PriorityQueue<>(Comparator.comparingLong(Visit::cost)
                .thenComparing(v -> v.point().toString()));
        var best = new HashMap<UUID, Long>();
        var previous = new HashMap<UUID, Edge>();
        queue.add(new Visit(request.origin(), 0));
        best.put(request.origin(), 0L);
        while (!queue.isEmpty()) {
            Visit current = queue.remove();
            if (current.cost() != best.get(current.point())) continue;
            if (graph.accesses().contains(current.point())) {
                var path = new ArrayDeque<UUID>();
                UUID point = current.point();
                while (!point.equals(request.origin())) {
                    Edge edge = previous.get(point);
                    path.addFirst(edge.id());
                    point = edge.from();
                }
                return new Outcome(200, "ROUTE_FOUND", current.point(), current.cost(), List.copyOf(path));
            }
            for (Edge edge : outbound.getOrDefault(current.point(), List.of())) {
                long candidate = Math.addExact(current.cost(), edge.millimetres());
                Long known = best.get(edge.to());
                if (known == null || candidate < known) {
                    best.put(edge.to(), candidate);
                    previous.put(edge.to(), edge);
                    queue.add(new Visit(edge.to(), candidate));
                }
            }
        }
        return new Outcome(200, "NO_ROUTE", null, null, List.of());
    }
}
