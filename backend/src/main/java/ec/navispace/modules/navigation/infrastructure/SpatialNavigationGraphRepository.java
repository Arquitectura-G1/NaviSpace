package ec.navispace.modules.navigation.infrastructure;

import ec.navispace.modules.navigation.application.NavigationGraphRepository;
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
import ec.navispace.modules.spatial.api.PublishedNetwork;
import ec.navispace.modules.spatial.api.SpatialReader;
import java.util.Optional;
import java.util.UUID;

/** One published BC02 snapshot per calculation. No separate point or place lookups. */
public final class SpatialNavigationGraphRepository implements NavigationGraphRepository {
    private static final Visibility PUBLIC = new Visibility(true, true, false);
    private final SpatialReader spatial;

    public SpatialNavigationGraphRepository(SpatialReader spatial) {
        this.spatial = spatial;
    }

    @Override
    public Optional<NavigationGraph> findPublicGraph(UUID spaceId) {
        Optional<PublishedNetwork> snapshot;
        try {
            snapshot = spatial.network(spaceId);
        } catch (RuntimeException failure) {
            throw new Unavailable(failure);
        }
        return snapshot.filter(network -> spaceId.equals(network.spaceId())).map(this::graph);
    }

    private NavigationGraph graph(PublishedNetwork network) {
        Scope scope = new Scope(network.organizationId(), network.spaceId());
        return new NavigationGraph(scope, PUBLIC,
                network.points().stream().map(p -> new Point(p.id(), scope, p.floorId(), p.accessPlaceId(),
                        position(p.position()), PUBLIC)).toList(),
                network.places().stream().map(p -> new Place(p.id(), scope, p.floorId(), PUBLIC,
                        p.navigationEnabled())).toList(),
                network.segments().stream().map(s -> segment(scope, s)).toList());
    }

    private static Position position(PublishedNetwork.Position p) {
        return new Position(p.longitude(), p.latitude());
    }

    private static Segment segment(Scope scope, PublishedNetwork.Segment s) {
        // BC02 publishes only enabled, verified, unblocked segments. Mobility is evaluated separately.
        Direction direction = s.bidirectional() ? Direction.BIDIRECTIONAL : Direction.FORWARD;
        return new Segment(s.id(), scope, s.fromPointId(), s.toPointId(), direction,
                connectionType(s.connectionType()), s.lengthMillimeters(),
                s.geometry().stream().map(SpatialNavigationGraphRepository::position).toList(),
                PUBLIC, true, true, false, false, stepFree(s));
    }

    private static ConnectionType connectionType(String name) {
        for (ConnectionType type : ConnectionType.values()) {
            if (type.name().equals(name)) return type;
        }
        return ConnectionType.OTHER;
    }

    private static MobilityCondition stepFree(PublishedNetwork.Segment segment) {
        MobilityCondition condition = null;
        for (var restriction : segment.restrictions()) {
            if (!"STEP_FREE".equals(restriction.code())) continue;
            // Ambiguous evidence cannot establish a step-free connection.
            if (condition != null || restriction.compatibility() == null) return null;
            condition = new MobilityCondition(Compatibility.valueOf(restriction.compatibility().name()),
                    restriction.evidencePresent(), restriction.verifiedAt());
        }
        return condition;
    }
}
