package ec.navispace.application.navigation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RouteResult(String status, UUID spaceId, UUID originPointId, UUID destinationPlaceId,
                          UUID destinationAccessPointId, Instant calculatedAt, boolean estimated,
                          BigDecimal distanceMeters, List<Segment> segments, FeatureCollection geometry,
                          List<Instruction> instructions, String message) {
    public record Segment(UUID segmentId, UUID fromPointId, UUID toPointId, UUID fromFloorId, UUID toFloorId,
                          String connectionType, BigDecimal distanceMeters) {}

    public record Instruction(String kind, String text, UUID segmentId, UUID fromFloorId, UUID toFloorId) {}

    public record FeatureCollection(String type, List<Feature> features) {
        public FeatureCollection(List<Feature> features) {
            this("FeatureCollection", List.copyOf(features));
        }
    }

    public record Feature(String type, Geometry geometry, FeatureProperties properties) {
        public Feature(Geometry geometry, FeatureProperties properties) {
            this("Feature", geometry, properties);
        }
    }

    public record FeatureProperties(String kind, UUID floorId, UUID segmentId, UUID toFloorId) {}

    public sealed interface Geometry permits PointGeometry, LineGeometry {}

    public record PointGeometry(String type, List<Double> coordinates) implements Geometry {
        public PointGeometry(List<Double> coordinates) {
            this("Point", coordinates);
        }
    }

    public record LineGeometry(String type, List<List<Double>> coordinates) implements Geometry {
        public LineGeometry(List<List<Double>> coordinates) {
            this("LineString", coordinates);
        }
    }
}
