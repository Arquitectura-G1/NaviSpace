package ec.navispace.modules.spatial.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The only way other modules read spatial data.
 * Every query returns empty if the space does not exist or is not public.
 */
public interface SpatialReader {
    /** Published network used to calculate routes. */
    Optional<PublishedNetwork> network(UUID spaceId);

    /** Points a visitor can choose as a starting point. */
    Optional<List<PublishedPoint>> selectablePoints(UUID spaceId);

    /** Published places that can be searched. */
    Optional<List<PublishedPlace>> searchablePlaces(UUID spaceId);

    record PublishedPoint(UUID id, String name, PublishedNetwork.Position location, UUID floorId, UUID placeId) {}

    record PublishedPlace(UUID id, String name, String code, String category, UUID floorId, boolean navigable,
                          PublishedNetwork.Position location) {}
}
