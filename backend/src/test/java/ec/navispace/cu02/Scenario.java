package ec.navispace.cu02;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Test-only model. No assumption about the production module layout. */
record Scenario(UUID space, UUID origin, UUID place, boolean stepFree) {
    enum Mobility { COMPATIBLE, INCOMPATIBLE, UNKNOWN }

    record Edge(UUID id, UUID from, UUID to, long millimetres, boolean enabled,
                boolean verified, boolean blocked, boolean restricted, Mobility mobility) {
        boolean usable(boolean stepFree) {
            return enabled && verified && !blocked && !restricted && millimetres > 0
                    && (!stepFree || mobility == Mobility.COMPATIBLE);
        }
    }

    // Nodes and accesses here are already scoped and public. Edges are directed.
    record Snapshot(Set<UUID> points, Set<UUID> accesses, List<Edge> edges) {
        Snapshot {
            points = Set.copyOf(points);
            accesses = Set.copyOf(accesses);
            edges = List.copyOf(edges);
            if (!points.containsAll(accesses)) throw new IllegalArgumentException("Access outside space");
        }
    }

    record Outcome(int http, String status, UUID access, Long millimetres, List<UUID> segments) {
        Outcome {
            segments = List.copyOf(segments);
        }
    }

    @FunctionalInterface
    interface RouteProbe {
        Outcome calculate(Scenario request) throws Exception;
    }

    @FunctionalInterface
    interface NetworkReader {
        Snapshot read(UUID space, UUID place);
    }
}
