package ec.navispace.modules.spatial.infrastructure;

import ec.navispace.modules.spatial.application.PublicCatalog.FeatureProperties;
import ec.navispace.modules.spatial.application.PublicCatalog.MapFeature;
import ec.navispace.modules.spatial.application.PublicCatalog.Reader;
import ec.navispace.modules.spatial.application.PublicCatalog.SpaceSlice;
import ec.navispace.modules.spatial.application.PublicCatalog.SpaceSummary;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class PostgisPublicCatalog implements Reader {
    private final JdbcClient jdbc;

    public PostgisPublicCatalog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public SpaceSlice spaces(long offset, int size) {
        return jdbc.sql("""
                WITH page AS (
                    SELECT id, name, code, description, normalize(lower(btrim(name))) COLLATE "C" AS sort_name
                    FROM navispace.public_space
                    ORDER BY sort_name, id
                    LIMIT :size OFFSET :offset
                ), totals AS (
                    SELECT count(*) AS total FROM navispace.public_space
                )
                SELECT page.id, page.name, page.code, page.description, totals.total
                FROM totals LEFT JOIN page ON true
                ORDER BY page.sort_name, page.id
                """)
                .param("size", size)
                .param("offset", offset)
                .query(rows -> {
                    List<SpaceSummary> items = new ArrayList<>();
                    rows.next();
                    long total = rows.getLong("total");
                    do {
                        UUID id = rows.getObject("id", UUID.class);
                        if (id != null) {
                            items.add(new SpaceSummary(id, rows.getString("name"), rows.getString("code"),
                                    rows.getString("description")));
                        }
                    } while (rows.next());
                    return new SpaceSlice(List.copyOf(items), total);
                });
    }

    @Override
    public Optional<List<MapFeature>> map(UUID spaceId, UUID floorId) {
        return jdbc.sql("""
                SELECT f.id, f.kind, f.name, f.floor_id, f.building_id, f.height_m, f.height_verification,
                       f.navigable, public.ST_AsGeoJSON(public.ST_ForcePolygonCCW(f.geometry), 15, 0) AS geojson
                FROM navispace.public_space s
                LEFT JOIN navispace.public_map_feature f ON f.physical_space_id = s.id
                     AND f.floor_id IS NOT DISTINCT FROM CAST(:floor AS uuid)
                WHERE s.id = :space
                ORDER BY f.kind, f.id
                """)
                .param("space", spaceId)
                .param("floor", floorId)
                .query(rows -> {
                    if (!rows.next()) {
                        return Optional.empty();
                    }
                    List<MapFeature> features = new ArrayList<>();
                    do {
                        UUID id = rows.getObject("id", UUID.class);
                        if (id != null) {
                            FeatureProperties properties = new FeatureProperties(rows.getString("kind"),
                                    rows.getString("name"), rows.getObject("floor_id", UUID.class),
                                    rows.getObject("building_id", UUID.class), rows.getBigDecimal("height_m"),
                                    rows.getString("height_verification"), rows.getObject("navigable", Boolean.class));
                            features.add(new MapFeature(id, rows.getString("geojson"), properties));
                        }
                    } while (rows.next());
                    return Optional.of(List.copyOf(features));
                });
    }
}
