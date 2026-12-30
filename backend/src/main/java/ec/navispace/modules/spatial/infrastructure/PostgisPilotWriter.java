package ec.navispace.modules.spatial.infrastructure;

import ec.navispace.modules.spatial.application.PilotImport.Dataset;
import ec.navispace.modules.spatial.application.PilotImport.Feature;
import ec.navispace.modules.spatial.application.PilotImport.NavigationPoint;
import ec.navispace.modules.spatial.application.PilotImport.Segment;
import ec.navispace.modules.spatial.application.PilotImport.Writer;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

public final class PostgisPilotWriter implements Writer {
    private final JdbcClient jdbc;
    private final TransactionOperations transaction;

    public PostgisPilotWriter(JdbcClient jdbc, TransactionOperations transaction) {
        this.jdbc = jdbc;
        this.transaction = transaction;
    }

    @Override
    public UUID write(Dataset dataset) {
        return transaction.execute(status -> {
            jdbc.sql("SET LOCAL ROLE navispace_owner").update();
            UUID organization = jdbc.sql("""
                    INSERT INTO navispace.organization AS existing (code, name)
                    VALUES ('UCE', 'Universidad Central del Ecuador')
                    ON CONFLICT (code) DO UPDATE SET code = existing.code RETURNING id
                    """).query(UUID.class).single();
            UUID space = jdbc.sql("""
                    WITH input AS (SELECT CAST(:manifest AS jsonb) AS manifest)
                    INSERT INTO navispace.physical_space AS existing
                        (organization_id, code, name, description, mapping_metadata, is_published, is_available)
                    SELECT :organization, 'UCE-FICA', 'Facultad de Ingeniería y Ciencias Aplicadas',
                        format('Cartografía provisional con fecha de fuente %s, pendiente de comprobación en campo. %s, %s.',
                            manifest->>'sourceDate', manifest->>'attribution', manifest->'licenses'->>0),
                        manifest || '{"importer":"UCE-FICA_DEVELOPMENT"}', true, true
                    FROM input
                    ON CONFLICT (organization_id, code) DO UPDATE
                    SET name = EXCLUDED.name, description = EXCLUDED.description, mapping_metadata = EXCLUDED.mapping_metadata
                    WHERE existing.mapping_metadata->>'importer' = 'UCE-FICA_DEVELOPMENT'
                      AND existing.verification_status = 'UNVERIFIED'
                    RETURNING id
                    """).param("organization", organization).param("manifest", dataset.manifest())
                    .query(UUID.class).optional()
                    .orElseThrow(() -> new IllegalArgumentException("UCE-FICA ya existe fuera de la muestra provisional."));

            Map<String, UUID> buildings = new HashMap<>();
            for (Feature building : dataset.buildings()) {
                buildings.put(building.key(), writeBuilding(space, dataset, building));
            }
            Map<String, UUID> places = new HashMap<>();
            Map<String, UUID> points = new HashMap<>();
            for (NavigationPoint point : dataset.points()) {
                UUID place = point.placeKey() == null ? null : places.computeIfAbsent(point.placeKey(), key ->
                        writePlace(organization, space, key, reference(buildings, key, point.feature().key())));
                points.put(point.feature().key(), writePoint(space, dataset, point, place));
            }
            for (Segment segment : dataset.segments()) {
                UUID id = writeSegment(space, dataset, segment, points);
                String compatibility = Boolean.FALSE.equals(segment.stepFree()) ? "INCOMPATIBLE" : "UNKNOWN";
                int mobilityRows = jdbc.sql("""
                        INSERT INTO navispace.segment_mobility AS existing (segment_id, mobility_code, compatibility_status)
                        VALUES (:segment, 'STEP_FREE', :compatibility)
                        ON CONFLICT (segment_id, mobility_code) DO UPDATE SET compatibility_status = EXCLUDED.compatibility_status
                        WHERE existing.verified_at IS NULL
                        """).param("segment", id).param("compatibility", compatibility).update();
                if (mobilityRows != 1) {
                    throw new IllegalArgumentException("El tramo ya tiene movilidad comprobada: " + segment.feature().key());
                }
            }
            return space;
        });
    }

    private UUID writeBuilding(UUID space, Dataset dataset, Feature feature) {
        return bindFeature(jdbc.sql("""
                INSERT INTO navispace.building AS existing
                    (physical_space_id, code, name, footprint, mapping_metadata, is_published, is_available)
                VALUES (:space, :key, :name, public.ST_Multi(public.ST_GeomFromGeoJSON(:geometry)),
                    CAST(:manifest AS jsonb) || jsonb_build_object('importer', 'UCE-FICA_DEVELOPMENT',
                        'properties', CAST(:properties AS jsonb)), true, true)
                ON CONFLICT (physical_space_id, code) DO UPDATE
                SET name = EXCLUDED.name, footprint = EXCLUDED.footprint, mapping_metadata = EXCLUDED.mapping_metadata
                WHERE existing.verification_status = 'UNVERIFIED' AND existing.mapping_metadata->>'importer' = 'UCE-FICA_DEVELOPMENT'
                RETURNING id
                """), space, dataset, feature).param("name", feature.name()).query(UUID.class).optional()
                .orElseThrow(() -> conflict(feature.key()));
    }

    private UUID writePlace(UUID organization, UUID space, String key, UUID building) {
        return jdbc.sql("""
                INSERT INTO navispace.place AS existing
                    (organization_id, physical_space_id, code, name, place_type, footprint, mapping_metadata)
                SELECT :organization, :space, b.code, b.name, 'OUTDOOR', b.footprint, b.mapping_metadata
                FROM navispace.building b WHERE b.id = :building AND b.physical_space_id = :space
                ON CONFLICT (physical_space_id, code) DO UPDATE
                SET name = EXCLUDED.name, footprint = EXCLUDED.footprint, mapping_metadata = EXCLUDED.mapping_metadata
                WHERE existing.verification_status = 'UNVERIFIED' AND existing.mapping_metadata->>'importer' = 'UCE-FICA_DEVELOPMENT'
                RETURNING id
                """).param("organization", organization).param("space", space).param("building", building)
                .query(UUID.class).optional().orElseThrow(() -> conflict(key));
    }

    private UUID writePoint(UUID space, Dataset dataset, NavigationPoint point, UUID place) {
        Feature feature = point.feature();
        return bindFeature(jdbc.sql("""
                INSERT INTO navispace.navigation_point AS existing
                    (physical_space_id, place_id, cartographic_key, name, point_role, location, mapping_metadata)
                VALUES (:space, :place, :key, :name, :role, public.ST_GeomFromGeoJSON(:geometry),
                    CAST(:manifest AS jsonb) || jsonb_build_object('importer', 'UCE-FICA_DEVELOPMENT',
                        'properties', CAST(:properties AS jsonb)))
                ON CONFLICT (physical_space_id, cartographic_key) DO UPDATE
                SET place_id = EXCLUDED.place_id, name = EXCLUDED.name, point_role = EXCLUDED.point_role,
                    location = EXCLUDED.location, mapping_metadata = EXCLUDED.mapping_metadata
                WHERE existing.verification_status = 'UNVERIFIED' AND existing.mapping_metadata->>'importer' = 'UCE-FICA_DEVELOPMENT'
                RETURNING id
                """), space, dataset, feature).param("place", place).param("name", feature.name()).param("role", point.role())
                .query(UUID.class).optional().orElseThrow(() -> conflict(feature.key()));
    }

    private UUID writeSegment(UUID space, Dataset dataset, Segment segment, Map<String, UUID> points) {
        Feature feature = segment.feature();
        UUID from = reference(points, segment.fromKey(), feature.key());
        UUID to = reference(points, segment.toKey(), feature.key());
        return bindFeature(jdbc.sql("""
                WITH line AS (SELECT public.ST_GeomFromGeoJSON(:geometry) AS geom)
                INSERT INTO navispace.navigation_segment AS existing (physical_space_id, cartographic_key,
                    from_point_id, to_point_id, geometry, length_m, length_method, direction, mapping_metadata)
                SELECT :space, :key, a.id, b.id, line.geom, public.ST_Length(CAST(line.geom AS public.geography)),
                    'POSTGIS_GEOGRAPHY', :direction,
                    CAST(:manifest AS jsonb) || jsonb_build_object('importer', 'UCE-FICA_DEVELOPMENT',
                        'properties', CAST(:properties AS jsonb))
                FROM navispace.navigation_point a CROSS JOIN navispace.navigation_point b CROSS JOIN line
                WHERE a.id = :from AND b.id = :to
                  AND public.ST_Equals(public.ST_StartPoint(line.geom), a.location)
                  AND public.ST_Equals(public.ST_EndPoint(line.geom), b.location)
                ON CONFLICT (physical_space_id, cartographic_key) DO UPDATE
                SET from_point_id = EXCLUDED.from_point_id, to_point_id = EXCLUDED.to_point_id, geometry = EXCLUDED.geometry,
                    length_m = EXCLUDED.length_m, length_method = EXCLUDED.length_method, direction = EXCLUDED.direction,
                    mapping_metadata = EXCLUDED.mapping_metadata
                WHERE existing.verification_status = 'UNVERIFIED' AND NOT existing.transitability_verified
                  AND existing.mapping_metadata->>'importer' = 'UCE-FICA_DEVELOPMENT'
                RETURNING id
                """), space, dataset, feature).param("from", from).param("to", to)
                .param("direction", segment.bidirectional() ? "BIDIRECTIONAL" : "FORWARD")
                .query(UUID.class).optional().orElseThrow(() -> new IllegalArgumentException(
                        "Los extremos no coinciden con sus puntos o el tramo no es provisional: " + feature.key()));
    }

    private static JdbcClient.StatementSpec bindFeature(JdbcClient.StatementSpec statement, UUID space,
                                                        Dataset dataset, Feature feature) {
        return statement.param("space", space).param("key", feature.key()).param("geometry", feature.geometry())
                .param("manifest", dataset.manifest()).param("properties", feature.sourceProperties());
    }

    private static UUID reference(Map<String, UUID> ids, String key, String element) {
        UUID id = ids.get(key);
        if (id == null) {
            throw new IllegalArgumentException(element + " referencia una clave inexistente en la carga: " + key);
        }
        return id;
    }

    private static IllegalArgumentException conflict(String key) {
        return new IllegalArgumentException("La clave ya existe fuera de la muestra provisional: " + key);
    }
}
