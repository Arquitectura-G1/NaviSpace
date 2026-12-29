package ec.navispace.modules.spatial.application;

import ec.navispace.domain.catalog.PageRequest;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class PublicCatalog {
    private final Reader reader;

    public PublicCatalog(Reader reader) {
        this.reader = reader;
    }

    public SpacePage spaces(BigInteger page, int size) {
        PageRequest request = new PageRequest(page, size);
        SpaceSlice result = reader.spaces(request.offset(), request.size());
        return new SpacePage(result.items(), new PageMeta(page, size, result.totalElements(),
                request.totalPages(result.totalElements())));
    }

    public Optional<List<MapFeature>> map(UUID spaceId, UUID floorId) {
        return reader.map(spaceId, floorId);
    }

    public interface Reader {
        SpaceSlice spaces(long offset, int size);
        Optional<List<MapFeature>> map(UUID spaceId, UUID floorId);
    }

    public record SpaceSummary(UUID id, String name, String code, String description) {}

    public record SpaceSlice(List<SpaceSummary> items, long totalElements) {}

    public record SpacePage(List<SpaceSummary> items, PageMeta page) {}

    public record PageMeta(BigInteger page, int size, long totalElements, long totalPages) {}

    public record MapFeature(UUID id, String geometry, FeatureProperties properties) {}

    public record FeatureProperties(String kind, String name, UUID floorId, UUID buildingId,
                                    BigDecimal heightMeters, String heightVerification, Boolean navigable) {}
}
