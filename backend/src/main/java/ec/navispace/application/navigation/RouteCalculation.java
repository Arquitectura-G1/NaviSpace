package ec.navispace.application.navigation;

import ec.navispace.application.navigation.RouteResult.Feature;
import ec.navispace.application.navigation.RouteResult.FeatureCollection;
import ec.navispace.application.navigation.RouteResult.FeatureProperties;
import ec.navispace.application.navigation.RouteResult.Instruction;
import ec.navispace.application.navigation.RouteResult.LineGeometry;
import ec.navispace.application.navigation.RouteResult.PointGeometry;
import ec.navispace.application.navigation.RouteResult.Segment;
import ec.navispace.domain.navigation.model.NavigationGraph;
import ec.navispace.domain.navigation.model.NavigationGraph.Point;
import ec.navispace.domain.navigation.model.NavigationGraph.Position;
import ec.navispace.domain.navigation.service.PedestrianRouter;
import ec.navispace.domain.navigation.service.PedestrianRouter.Journey;
import ec.navispace.domain.navigation.service.PedestrianRouter.Traversal;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class RouteCalculation {
    private final NavigationGraphRepository repository;
    private final PedestrianRouter router;
    private final Clock clock;

    public RouteCalculation(NavigationGraphRepository repository, PedestrianRouter router, Clock clock) {
        this.repository = repository;
        this.router = router;
        this.clock = clock;
    }

    public RouteResult calculate(UUID spaceId, UUID originPointId, UUID destinationPlaceId, boolean stepFree) {
        NavigationGraph graph;
        try {
            graph = repository.findPublicGraph(spaceId)
                    .filter(candidate -> spaceId.equals(candidate.scope().spaceId()) && candidate.visibility().isPublic())
                    .orElseThrow(() -> new Failure(FailureKind.SPACE_NOT_FOUND));
        } catch (NavigationGraphRepository.Unavailable unavailable) {
            throw new Failure(FailureKind.UNAVAILABLE);
        }

        Journey journey;
        try {
            journey = router.calculate(graph, originPointId, destinationPlaceId, stepFree);
        } catch (PedestrianRouter.InvalidSelection invalid) {
            throw new Failure(FailureKind.INVALID_SELECTION);
        }
        String message = switch (journey.status()) {
            case ROUTE_FOUND -> "Hay una ruta peatonal disponible.";
            case ALREADY_AT_DESTINATION -> "Ya estás en el acceso de tu destino.";
            case NO_ROUTE -> stepFree ? "No hay una ruta disponible con acceso sin escalones verificado."
                    : "No hay una ruta peatonal disponible.";
        };
        Point access = journey.destinationAccess();
        return new RouteResult(journey.status().name(), spaceId, originPointId, destinationPlaceId,
                access == null ? null : access.id(), clock.instant(), true,
                journey.distanceMillimeters() == null ? null : meters(journey.distanceMillimeters()),
                journey.traversals().stream().map(RouteCalculation::segment).toList(),
                new FeatureCollection(features(journey)), instructions(journey, message), message);
    }

    private static Segment segment(Traversal step) {
        return new Segment(step.segment().id(), step.from().id(), step.to().id(), step.from().floorId(),
                step.to().floorId(), step.segment().connectionType().name(), meters(step.segment().lengthMillimeters()));
    }

    private static List<Feature> features(Journey journey) {
        if (journey.traversals().isEmpty()) {
            return List.of();
        }
        List<Feature> features = new ArrayList<>();
        features.add(marker("ORIGIN", journey.traversals().getFirst().from(), null, null));
        for (Traversal step : journey.traversals()) {
            UUID id = step.segment().id();
            if (changesLevel(step)) {
                features.add(marker("TRANSITION", step.from(), id, step.to().floorId()));
            } else if (!step.geometry().isEmpty()) {
                features.add(new Feature(new LineGeometry(step.geometry().stream().map(RouteCalculation::coordinates).toList()),
                        new FeatureProperties("ROUTE_LINE", step.from().floorId(), id, null)));
            }
        }
        features.add(marker("DESTINATION", journey.destinationAccess(), null, null));
        return features;
    }

    private static Feature marker(String kind, Point point, UUID segmentId, UUID toFloorId) {
        return new Feature(new PointGeometry(coordinates(point.position())),
                new FeatureProperties(kind, point.floorId(), segmentId, toFloorId));
    }

    private static List<Instruction> instructions(Journey journey, String message) {
        return switch (journey.status()) {
            case NO_ROUTE -> List.of();
            case ALREADY_AT_DESTINATION -> List.of(new Instruction("ALREADY_AT_DESTINATION", message, null, null, null));
            case ROUTE_FOUND -> arrivalInstructions(journey);
        };
    }

    private static List<Instruction> arrivalInstructions(Journey journey) {
        List<Instruction> instructions = new ArrayList<>();
        for (Traversal step : journey.traversals()) {
            boolean changeLevel = changesLevel(step);
            String action = switch (step.segment().connectionType()) {
                case PATH -> "Sigue el camino.";
                case CORRIDOR -> "Sigue por el pasillo.";
                case DOORWAY -> "Cruza la puerta.";
                case STAIRS -> "Utiliza las escaleras.";
                case RAMP -> "Utiliza la rampa.";
                case ELEVATOR -> "Toma el ascensor.";
                case OTHER -> "Continúa hasta el siguiente punto de navegación.";
            };
            instructions.add(new Instruction(changeLevel ? "CHANGE_LEVEL" : "CONTINUE",
                    changeLevel ? "Cambia de nivel. " + action : action,
                    step.segment().id(), step.from().floorId(), step.to().floorId()));
        }
        instructions.add(new Instruction("ARRIVAL", "Has llegado al acceso de tu destino.",
                null, null, journey.destinationAccess().floorId()));
        return List.copyOf(instructions);
    }

    private static boolean changesLevel(Traversal step) {
        return !Objects.equals(step.from().floorId(), step.to().floorId());
    }

    private static List<Double> coordinates(Position position) {
        return List.of(position.longitude(), position.latitude());
    }

    private static BigDecimal meters(long millimeters) {
        return BigDecimal.valueOf(millimeters, 3);
    }

    public enum FailureKind { SPACE_NOT_FOUND, INVALID_SELECTION, UNAVAILABLE }

    public static final class Failure extends RuntimeException {
        private final FailureKind kind;

        private Failure(FailureKind kind) {
            this.kind = kind;
        }

        public FailureKind kind() {
            return kind;
        }
    }
}
