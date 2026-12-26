package ec.navispace.application.discovery;

import ec.navispace.domain.discovery.SearchCriteria;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import java.math.BigInteger;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Read-only CU01/CU07 operations. The reader is responsible for publication and scope. */
public final class PublicDiscovery {
    public interface Reader {
        /** Empty optional means the space is not publicly consultable.
         * A present empty list means the space exists but has no selectable points.
         * Include only available, published, selectable points and public references.
         */
        Optional<List<PointSummary>> selectablePoints(UUID spaceId);

        /** Include only published, available, unrestricted places or services in the requested space.
         * Preserve the real navigable flag, never infer it from a name.
         */
        Optional<List<SearchItem>> publishedCatalog(UUID spaceId);
    }

    public record Point(String type, List<Double> coordinates) {
        public Point {
            coordinates = List.copyOf(coordinates);
            if (!"Point".equals(type) || coordinates.size() != 2
                    || !Double.isFinite(coordinates.get(0)) || !Double.isFinite(coordinates.get(1))
                    || Math.abs(coordinates.get(0)) > 180 || Math.abs(coordinates.get(1)) > 90) {
                throw new IllegalArgumentException("Se requiere un punto WGS84 [longitud, latitud].");
            }
        }
    }
    public record PointSummary(UUID id, String name, Point location, UUID floorId, UUID placeId) {
        public PointSummary {
            Objects.requireNonNull(id);
            Objects.requireNonNull(location);
        }
    }
    public record SearchItem(Kind kind, UUID id, String name, String code, String category,
                             UUID placeId, UUID floorId, boolean navigable, Point location) {
        public SearchItem {
            Objects.requireNonNull(kind);
            Objects.requireNonNull(id);
            Objects.requireNonNull(name);
            Objects.requireNonNull(category);
            Objects.requireNonNull(placeId);
        }
    }

    public record PageMeta(BigInteger page, int size, long totalElements, long totalPages) {}
    public record PointPage(List<PointSummary> items, PageMeta page) {}
    // Promotions are intentionally empty in this pilot; no fabricated offers.
    public record SearchResultPage(List<SearchItem> items, PageMeta page, List<Object> promotions) {}

    private record Window(BigInteger page, int size) {
        Window {
            if (page.signum() < 0 || size < 1 || size > 100) {
                throw new IllegalArgumentException("page >= 0 y size entre 1 y 100.");
            }
        }
        <T> List<T> slice(List<T> all) {
            BigInteger start = page.multiply(BigInteger.valueOf(size));
            if (start.compareTo(BigInteger.valueOf(all.size())) >= 0) return List.of();
            int index = start.intValueExact();
            return List.copyOf(all.subList(index, (int) Math.min((long) index + size, all.size())));
        }
        PageMeta metadata(int total) {
            return new PageMeta(page, size, total, (total + (long) size - 1) / size);
        }
    }

    private final Reader reader;

    public PublicDiscovery(Reader reader) {
        this.reader = Objects.requireNonNull(reader);
    }

    public Optional<PointSummary> resolve(UUID spaceId, UUID pointId) {
        return reader.selectablePoints(spaceId).flatMap(points -> points.stream()
                .filter(point -> point.id().equals(pointId)).findFirst());
    }

    public Optional<PointPage> points(UUID spaceId, UUID floorId, BigInteger page, int size) {
        Window window = new Window(page, size);
        return reader.selectablePoints(spaceId).map(points -> {
            List<PointSummary> sorted = points.stream()
                    .filter(p -> floorId == null || floorId.equals(p.floorId()))
                    .sorted(Comparator.comparing((PointSummary p) -> p.name() == null
                                    ? null : SearchCriteria.normalize(p.name()), Comparator.nullsLast(Comparator.naturalOrder()))
                            .thenComparing(p -> p.id().toString()))
                    .toList();
            return new PointPage(window.slice(sorted), window.metadata(sorted.size()));
        });
    }

    public Optional<SearchResultPage> search(UUID spaceId, String q, String category, String kind,
                                              BigInteger page, int size) {
        Window window = new Window(page, size);
        SearchCriteria criteria = SearchCriteria.from(q, category, kind);
        return reader.publishedCatalog(spaceId).map(items -> {
            record Ranked(SearchItem item, int rank) {}
            List<SearchItem> sorted = items.stream()
                    .map(i -> new Ranked(i, criteria.rank(i.kind(), i.name(), i.code(), i.category())))
                    .filter(i -> i.rank() != SearchCriteria.NO_MATCH)
                    .sorted(Comparator.comparingInt(Ranked::rank)
                            .thenComparing(i -> SearchCriteria.normalize(i.item().name()))
                            .thenComparing(i -> i.item().id().toString())
                            .thenComparing(i -> i.item().kind()))
                    .map(Ranked::item)
                    .toList();
            return new SearchResultPage(window.slice(sorted), window.metadata(sorted.size()), List.of());
        });
    }
}
