package ec.navispace.infrastructure.discovery;

import ec.navispace.application.discovery.PublicDiscovery.Point;
import ec.navispace.application.discovery.PublicDiscovery.PointSummary;
import ec.navispace.application.discovery.PublicDiscovery.Reader;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import ec.navispace.modules.spatial.api.PublishedNetwork.Position;
import ec.navispace.modules.spatial.api.SpatialReader;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPlace;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPoint;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Discovery's only source of spatial data: the public contract of BC02. There is no SQL here.
 * Exceptions raised by the contract are not wrapped, so the controller can still map an
 * unavailable catalog to 503.
 */
public final class SpatialDiscoveryReader implements Reader {
    private final SpatialReader spatial;

    public SpatialDiscoveryReader(SpatialReader spatial) {
        this.spatial = Objects.requireNonNull(spatial);
    }

    @Override
    public Optional<List<PointSummary>> selectablePoints(UUID spaceId) {
        return spatial.selectablePoints(spaceId)
                .map(points -> points.stream().map(SpatialDiscoveryReader::summary).toList());
    }

    @Override
    public Optional<List<SearchItem>> publishedCatalog(UUID spaceId) {
        return spatial.searchablePlaces(spaceId)
                .map(places -> places.stream().map(SpatialDiscoveryReader::item).toList());
    }

    private static PointSummary summary(PublishedPoint point) {
        return new PointSummary(point.id(), point.name(), location(point.location()),
                point.floorId(), point.placeId());
    }

    /** Today public_search_item only emits PLACE rows, and the result id is the place id. */
    private static SearchItem item(PublishedPlace place) {
        return new SearchItem(Kind.PLACE, place.id(), place.name(), place.code(), place.category(),
                place.id(), place.floorId(), place.navigable(), location(place.location()));
    }

    private static Point location(Position position) {
        return position == null ? null
                : new Point("Point", List.of(position.longitude(), position.latitude()));
    }
}