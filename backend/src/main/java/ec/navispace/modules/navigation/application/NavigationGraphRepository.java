package ec.navispace.modules.navigation.application;

import ec.navispace.modules.navigation.domain.model.NavigationGraph;
import java.util.Optional;
import java.util.UUID;

public interface NavigationGraphRepository {
    /**
     * Reads a consistent snapshot for the requested space and its trusted organization, with effective
     * visibility from related levels and buildings. An absent or non-public space returns empty.
     * The snapshot carries registered geometries in stored segment orientation, exact millimeter costs,
     * and the presence of mobility evidence without exposing the evidence reference.
     */
    Optional<NavigationGraph> findPublicGraph(UUID spaceId);

    final class Unavailable extends RuntimeException {
        public Unavailable() {}
        public Unavailable(Throwable cause) {
            super(cause);
        }
    }
}
