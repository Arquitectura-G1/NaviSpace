package ec.navispace.modules.discovery.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Public read contract of Discovery (BC03). Other modules use only this interface to check a
 * selectable point or to run the conventional, non-AI search of published places.
 */
public interface DiscoveryQueries {
    /** Empty if the space is hidden or unknown, or the point is not selectable in it. */
    Optional<SelectablePoint> selectablePoint(UUID spaceId, UUID pointId);

    /**
     * Conventional (non-AI) ranked search of published places, at most {@code limit} results.
     * An empty Optional means a hidden or unknown space. An empty list means a public space
     * without matches.
     *
     * @throws IllegalArgumentException if the text is blank or the limit is outside 1..100
     */
    Optional<List<FoundPlace>> searchPlaces(UUID spaceId, String text, int limit);

    /** WGS84 coordinates. */
    record Location(double longitude, double latitude) {}

    record SelectablePoint(UUID id, String name, Location location, UUID floorId, UUID placeId) {}

    record FoundPlace(UUID placeId, String name, String code, String category,
                      UUID floorId, boolean navigable, Location location) {}
}