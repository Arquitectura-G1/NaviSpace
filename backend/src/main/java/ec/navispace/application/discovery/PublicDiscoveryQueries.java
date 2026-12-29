package ec.navispace.application.discovery;

import ec.navispace.application.discovery.PublicDiscovery.Point;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.modules.discovery.api.DiscoveryQueries;
import java.math.BigInteger;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Implements the public contract of Discovery over {@link PublicDiscovery}.
 *
 * <p>No module consumes this yet. It exists so the contract is real and tested; the first
 * consumer (CU02 origin validation, or a future assistant) should use it instead of repeating
 * the rule.
 */
public final class PublicDiscoveryQueries implements DiscoveryQueries {
    private final PublicDiscovery discovery;

    public PublicDiscoveryQueries(PublicDiscovery discovery) {
        this.discovery = Objects.requireNonNull(discovery);
    }

    @Override
    public Optional<SelectablePoint> selectablePoint(UUID spaceId, UUID pointId) {
        return discovery.resolve(spaceId, pointId).map(point -> new SelectablePoint(point.id(), point.name(),
                location(point.location()), point.floorId(), point.placeId()));
    }

    @Override
    public Optional<List<FoundPlace>> searchPlaces(UUID spaceId, String text, int limit) {
        return discovery.search(spaceId, text, null, "PLACE", BigInteger.ZERO, limit)
                .map(page -> page.items().stream().map(PublicDiscoveryQueries::place).toList());
    }

    private static FoundPlace place(SearchItem item) {
        return new FoundPlace(item.placeId(), item.name(), item.code(), item.category(),
                item.floorId(), item.navigable(), location(item.location()));
    }

    private static Location location(Point point) {
        return point == null ? null : new Location(point.coordinates().get(0), point.coordinates().get(1));
    }
}