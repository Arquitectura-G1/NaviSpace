package ec.navispace.modules.navigation.domain.model;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record NavigationGraph(Scope scope, Visibility visibility, List<Point> points,
                              List<Place> places, List<Segment> segments) {
    public NavigationGraph {
        Objects.requireNonNull(scope);
        Objects.requireNonNull(visibility);
        points = List.copyOf(points);
        places = List.copyOf(places);
        segments = List.copyOf(segments);
    }

    public record Scope(UUID organizationId, UUID spaceId) {
        public Scope {
            Objects.requireNonNull(organizationId);
            Objects.requireNonNull(spaceId);
        }
    }

    public record Visibility(boolean published, boolean available, boolean restricted) {
        public boolean isPublic() {
            return published && available && !restricted;
        }
    }

    public record Position(double longitude, double latitude) {
        public Position {
            if (!(longitude >= -180 && longitude <= 180 && latitude >= -90 && latitude <= 90)) {
                throw new IllegalArgumentException("Coordinates must be valid WGS84 longitude and latitude");
            }
        }
    }

    public record Point(UUID id, Scope scope, UUID floorId, UUID placeId, Position position,
                        Visibility visibility) {
        public Point {
            Objects.requireNonNull(id);
            Objects.requireNonNull(scope);
            Objects.requireNonNull(position);
            Objects.requireNonNull(visibility);
        }
    }

    public record Place(UUID id, Scope scope, UUID floorId, Visibility visibility, boolean navigationEnabled) {
        public Place {
            Objects.requireNonNull(id);
            Objects.requireNonNull(scope);
            Objects.requireNonNull(visibility);
        }
    }

    public enum Direction { FORWARD, REVERSE, BIDIRECTIONAL }

    public enum ConnectionType { PATH, CORRIDOR, DOORWAY, STAIRS, RAMP, ELEVATOR, OTHER }

    public enum Compatibility { COMPATIBLE, INCOMPATIBLE, UNKNOWN }

    public record MobilityCondition(Compatibility compatibility, boolean evidencePresent, LocalDate verifiedAt) {
        public MobilityCondition {
            Objects.requireNonNull(compatibility);
        }

        public boolean isVerifiedCompatible() {
            return compatibility == Compatibility.COMPATIBLE && evidencePresent && verifiedAt != null;
        }
    }

    /** Geometry follows the stored from-to direction. Distances use exact integer millimeters. */
    public record Segment(UUID id, Scope scope, UUID fromPointId, UUID toPointId, Direction direction,
                          ConnectionType connectionType, long lengthMillimeters, List<Position> geometry,
                          Visibility visibility, boolean navigationEnabled, boolean transitabilityVerified,
                          boolean blocked, boolean navigationRestricted, MobilityCondition stepFree) {
        public Segment {
            Objects.requireNonNull(id);
            Objects.requireNonNull(scope);
            Objects.requireNonNull(fromPointId);
            Objects.requireNonNull(toPointId);
            Objects.requireNonNull(direction);
            Objects.requireNonNull(connectionType);
            Objects.requireNonNull(visibility);
            geometry = List.copyOf(geometry);
            if (fromPointId.equals(toPointId) || lengthMillimeters <= 0 || lengthMillimeters > 999_999_999_999L
                    || geometry.size() == 1) {
                throw new IllegalArgumentException("Invalid pedestrian segment");
            }
        }

        public boolean isTraversable(boolean requiresStepFree) {
            return visibility.isPublic() && navigationEnabled && transitabilityVerified && !blocked
                    && !navigationRestricted && (!requiresStepFree || (stepFree != null && stepFree.isVerifiedCompatible()));
        }
    }
}
