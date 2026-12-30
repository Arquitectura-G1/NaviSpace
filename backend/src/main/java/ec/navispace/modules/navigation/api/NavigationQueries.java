package ec.navispace.modules.navigation.api;

import java.util.UUID;

/** BC01's public contract. Neither callers nor the route result depend on the internal graph. */
public interface NavigationQueries {
    RouteResult calculate(UUID spaceId, UUID originPointId, UUID destinationPlaceId, boolean stepFree);

    enum FailureKind { SPACE_NOT_FOUND, INVALID_SELECTION, UNAVAILABLE }

    final class Failure extends RuntimeException {
        private final FailureKind kind;

        public Failure(FailureKind kind) {
            this.kind = kind;
        }

        public FailureKind kind() {
            return kind;
        }
    }
}
