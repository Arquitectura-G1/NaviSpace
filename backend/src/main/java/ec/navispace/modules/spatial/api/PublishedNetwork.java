package ec.navispace.modules.spatial.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Published pedestrian network of a space. Only includes verified and available segments. */
public record PublishedNetwork(UUID organizationId, UUID spaceId, List<Point> points, List<Place> places,
                               List<Segment> segments) {
    public PublishedNetwork {
        points = List.copyOf(points);
        places = List.copyOf(places);
        segments = List.copyOf(segments);
    }

    /** WGS84 coordinates, in longitude and latitude order. */
    public record Position(double longitude, double latitude) {}

    /** accessPlaceId is the place this point gives access to, or null if it is not an entrance. */
    public record Point(UUID id, UUID floorId, UUID accessPlaceId, Position position) {}

    public record Place(UUID id, UUID floorId, boolean navigationEnabled) {}

    /** If it is not bidirectional, it can only be walked from fromPointId to toPointId. */
    public record Segment(UUID id, UUID fromPointId, UUID toPointId, boolean bidirectional, String connectionType,
                          long lengthMillimeters, List<Position> geometry, List<MobilityRestriction> restrictions) {
        public Segment {
            geometry = List.copyOf(geometry);
            restrictions = List.copyOf(restrictions);
        }
    }

    /** A new restriction is just another code in the list, for example STEP_FREE. */
    public record MobilityRestriction(String code, Compatibility compatibility, boolean evidencePresent,
                                      LocalDate verifiedAt) {}

    public enum Compatibility { COMPATIBLE, INCOMPATIBLE, UNKNOWN }
}
