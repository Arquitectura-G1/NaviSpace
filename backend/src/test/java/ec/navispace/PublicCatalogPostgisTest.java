package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.modules.spatial.application.PilotImport;
import ec.navispace.modules.spatial.application.PilotImport.Dataset;
import ec.navispace.modules.spatial.application.PilotImport.Feature;
import ec.navispace.modules.spatial.application.PilotImport.Segment;
import ec.navispace.modules.spatial.infrastructure.PilotGeoJson;
import ec.navispace.modules.spatial.infrastructure.PostgisPilotWriter;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.yaml.snakeyaml.Yaml;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@EnabledIfEnvironmentVariable(named = "NAVI_TEST_JDBC_URL", matches = ".+")
@EnabledIfEnvironmentVariable(named = "NAVI_TEST_MIGRATOR_PASSWORD_FILE", matches = ".+")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PublicCatalogPostgisTest {
    private static final String SPACES = "/api/v1/public/spaces";
    private static final UUID EXTERIOR = id(11);
    private static final UUID EMPTY = id(12);
    private static final UUID HIDDEN = id(13);
    private static final UUID LEVEL = id(31);
    private static final UUID OTHER_LEVEL = id(32);
    private static final UUID RESTRICTED_LEVEL = id(33);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static JdbcClient owner;
    private static TransactionTemplate transaction;
    private static PilotImport importer;
    private static Dataset pilot;
    private static UUID pilotId;
    private static JsonNode contract;

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcClient runtime;

    @BeforeAll
    static void seedDedicatedDatabase() throws IOException {
        try (var source = Files.newBufferedReader(Path.of("../docs/api/openapi.yaml"))) {
            contract = JSON.valueToTree(new Yaml().load(source));
        }
        String url = System.getenv("NAVI_TEST_JDBC_URL");
        String password = Files.readString(Path.of(System.getenv("NAVI_TEST_MIGRATOR_PASSWORD_FILE"))).stripTrailing();
        var dataSource = new DriverManagerDataSource(url, "navispace_migrator", password);
        owner = JdbcClient.create(dataSource);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        importer = new PilotImport(new PostgisPilotWriter(owner, transaction));
        pilot = PilotGeoJson.read(Path.of("../data/pilot/uce-fica"));
        pilotId = importer.load(pilot).spaceId();

        var fixtures = new ResourceDatabasePopulator(new ClassPathResource("navi-11-synthetic.sql"));
        fixtures.setSqlScriptEncoding("UTF-8");
        asOwner(() -> fixtures.execute(dataSource));
    }

    @Test
    void migrationsAppliedAndRuntimeCanOnlyReadPublicProjections() {
        asOwner(() -> assertThat(owner.sql("SELECT version FROM navispace.flyway_schema_history WHERE success ORDER BY installed_rank")
                .query(String.class).list()).contains("1", "2"));
        assertThat(runtime.sql("""
                SELECT has_table_privilege('navispace.public_map_feature', 'SELECT')
                    AND NOT has_table_privilege('navispace.public_map_feature', 'INSERT')
                    AND NOT has_table_privilege('navispace.building', 'SELECT')
                    AND NOT has_table_privilege('navispace.navigation_point', 'SELECT')
                    AND NOT has_table_privilege('navispace.navigation_segment', 'SELECT')
                    AND NOT has_schema_privilege('navispace', 'CREATE')
                """).query(Boolean.class).single()).isTrue();
    }

    @Test
    void reimportCorrectsLegacyNameAndKeepsAllFeatureUuidsAndCounts() {
        asOwner(() -> assertThat(owner.sql("UPDATE navispace.physical_space SET name = :name WHERE id = :space")
                .param("name", "Facultad de Ingeniería, Ciencias Físicas y Matemáticas")
                .param("space", pilotId).update()).isEqualTo(1));

        List<Map<String, Object>> before = snapshot();
        assertThat(before).hasSize(25);
        assertThat(before).filteredOn(row -> "building".equals(row.get("kind"))).hasSize(11);
        assertThat(before).filteredOn(row -> "point".equals(row.get("kind"))).hasSize(7);
        assertThat(before).filteredOn(row -> "segment".equals(row.get("kind"))).hasSize(6);

        assertThat(importer.load(pilot)).isEqualTo(new PilotImport.Result(pilotId, 11, 7, 6));
        assertThat(runtime.sql("SELECT name FROM navispace.public_space WHERE id = :space AND code = 'UCE-FICA'")
                .param("space", pilotId).query(String.class).single())
                .isEqualTo("Facultad de Ingeniería y Ciencias Aplicadas");
        assertThat(snapshot()).isEqualTo(before);
    }

    @Test
    void brokenReferenceRollsBackEvenAfterAnEarlierInsert() {
        List<Map<String, Object>> before = snapshot();
        var buildings = new ArrayList<>(pilot.buildings());
        Feature building = buildings.getFirst();
        buildings.add(new Feature("rollback-probe", building.name(), building.geometry(), building.sourceProperties()));
        var segments = new ArrayList<>(pilot.segments());
        Segment last = segments.removeLast();
        segments.add(new Segment(last.feature(), last.fromKey(), "missing-point", last.bidirectional(), last.stepFree()));
        Dataset invalid = new Dataset(pilot.manifest(), buildings, pilot.points(), segments);

        assertThatThrownBy(() -> importer.load(invalid)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("missing-point");
        assertThat(snapshot()).isEqualTo(before);
    }

    @Test
    void scopeAndGeometryConstraintsRejectInvalidWrites() {
        assertThatThrownBy(() -> asOwner(() -> owner.sql("""
                INSERT INTO navispace.place (organization_id, physical_space_id, name, place_type)
                VALUES (:organization, :space, 'Fixture', 'OUTDOOR')
                """).param("organization", id(2)).param("space", EXTERIOR).update()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> asOwner(() -> owner.sql("""
                INSERT INTO navispace.floor (physical_space_id, building_id, level_code, name, sort_order)
                VALUES (:space, :building, 'invalid', 'Fixture', 0)
                """).param("space", EXTERIOR).param("building", id(22)).update()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> asOwner(() -> owner.sql("""
                INSERT INTO navispace.navigation_point (physical_space_id, point_role, location)
                VALUES (:space, 'JUNCTION', public.ST_GeomFromText('POINT(181 0)', 4326))
                """).param("space", EXTERIOR).update())).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> asOwner(() -> owner.sql("""
                INSERT INTO navispace.navigation_point (physical_space_id, point_role, location)
                VALUES (:space, 'JUNCTION', public.ST_GeomFromText('POINT(0 0)', 3857))
                """).param("space", EXTERIOR).update())).hasMessageContaining("SRID");
        assertThatThrownBy(() -> asOwner(() -> owner.sql("""
                INSERT INTO navispace.navigation_segment
                    (physical_space_id, from_point_id, to_point_id, length_m, length_method, direction)
                SELECT :other_space, from_point_id, to_point_id, length_m, length_method, direction
                FROM navispace.navigation_segment
                WHERE physical_space_id = :pilot AND cartographic_key = 'tramo-1'
                """).param("other_space", EXTERIOR).param("pilot", pilotId).update()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void pilotAccessLinksToLabAndSegmentsKeepDirectionLengthAndMobility() {
        asOwner(() -> {
            assertThat(owner.sql("""
                    SELECT p.name FROM navispace.navigation_point n JOIN navispace.place p ON p.id = n.place_id
                    WHERE n.physical_space_id = :space AND n.cartographic_key = 'acceso-hidraulica'
                      AND p.code = 'lab-hidraulica' AND NOT p.navigation_enabled
                    """).param("space", pilotId).query(String.class).single()).isEqualTo("Laboratorio de Hidráulica");
            assertThat(owner.sql("""
                    SELECT count(*) FROM navispace.navigation_segment s JOIN navispace.segment_mobility m ON m.segment_id = s.id
                    WHERE s.physical_space_id = :space AND s.direction = 'BIDIRECTIONAL'
                      AND s.length_m = round(CAST(public.ST_Length(CAST(s.geometry AS public.geography)) AS numeric), 3)
                      AND s.length_m > 0 AND NOT s.transitability_verified AND NOT s.navigation_enabled
                      AND s.mapping_metadata->>'sourceDate' = '2026-12-22' AND m.verified_at IS NULL
                      AND m.compatibility_status = CASE s.cartographic_key WHEN 'tramo-5' THEN 'INCOMPATIBLE' ELSE 'UNKNOWN' END
                    """).param("space", pilotId).query(Integer.class).single()).isEqualTo(6);
            assertThat(owner.sql("""
                    SELECT p.cartographic_key FROM navispace.navigation_segment s
                    JOIN navispace.navigation_point p ON p.id = s.from_point_id
                    WHERE s.physical_space_id = :space AND s.cartographic_key = 'tramo-1'
                    """).param("space", pilotId).query(String.class).single()).isEqualTo("entrada-facultad");
        });
    }

    @Test
    void pagesPublishedSpacesWithStableOrderAndRequiredNulls() throws Exception {
        JsonNode first = request(SPACES + "?page=0&size=1", 200, "application/json");
        JsonNode second = request(SPACES + "?page=1&size=1", 200, "application/json");
        JsonNode last = request(SPACES + "?page=3&size=1", 200, "application/json");
        assertContractFields("SpacePage", first);
        assertContractFields("PageMeta", first.path("page"));
        assertThat(first.path("page").path("page").intValue()).isZero();
        assertThat(first.path("page").path("size").intValue()).isEqualTo(1);
        assertThat(first.path("page").path("totalElements").intValue()).isEqualTo(3);
        assertThat(first.path("page").path("totalPages").intValue()).isEqualTo(3);
        JsonNode summary = first.path("items").get(0);
        assertContractFields("SpaceSummary", summary);
        assertThat(summary.path("id").stringValue()).isEqualTo(EXTERIOR.toString());
        assertThat(summary.path("code").isNull()).isTrue();
        assertThat(summary.path("description").isNull()).isTrue();
        assertThat(second.path("items").get(0).path("id").stringValue()).isEqualTo(EMPTY.toString());
        assertThat(last.path("items").isEmpty()).isTrue();
        assertThat(last.path("page").path("totalElements").intValue()).isEqualTo(3);
        String largeIndex = "10000000000000000000";
        JsonNode beyond = request(SPACES + "?page=" + largeIndex, 200, "application/json");
        assertThat(beyond.path("items").isEmpty()).isTrue();
        assertThat(beyond.path("page").path("page").bigIntegerValue()).isEqualTo(new BigInteger(largeIndex));
    }

    @Test
    void exteriorMapExposesOnlyAuthorizedFeaturesAndContractFields() throws Exception {
        JsonNode map = map(pilotId, "");
        assertContractFields("MapFeatureCollection", map);
        assertThat(map.path("type").stringValue()).isEqualTo("FeatureCollection");
        assertThat(map.path("features").size()).isEqualTo(11);
        for (JsonNode feature : map.path("features")) {
            assertContractFields("MapFeature", feature);
            assertThat(feature.path("type").stringValue()).isEqualTo("Feature");
            assertThat(feature.path("geometry").path("type").stringValue()).isEqualTo("MultiPolygon");
            assertContractFields("MultiPolygon", feature.path("geometry"));
            JsonNode properties = feature.path("properties");
            assertContractFields("MapFeatureProperties", properties);
            assertThat(properties.path("kind").stringValue()).isEqualTo("BUILDING");
            assertThat(properties.path("buildingId")).isEqualTo(feature.path("id"));
            for (String nullable : List.of("floorId", "heightMeters", "heightVerification", "navigable")) {
                assertThat(properties.path(nullable).isNull()).isTrue();
            }
        }
        assertThat(featureNames(map(EXTERIOR, ""))).containsExactly("Visible exterior", "Exterior público");
    }

    @Test
    void floorFilterExcludesRestrictedAndCrossSpaceDataAndAllowsEmptyCollections() throws Exception {
        assertThat(featureNames(map(EXTERIOR, "?floorId=" + LEVEL))).containsExactly("Nivel público", "Lugar interior");
        assertThat(featureNames(map(EXTERIOR, "?floorId=" + OTHER_LEVEL))).isEmpty();
        assertThat(featureNames(map(EXTERIOR, "?floorId=" + RESTRICTED_LEVEL))).isEmpty();
        assertThat(map(EMPTY, "")).isEqualTo(JSON.readTree("""
                {"type":"FeatureCollection","features":[]}
                """));
    }

    @Test
    void invalidInputAndUnknownOrHiddenSpacesReturnContractProblems() throws Exception {
        assertProblem(request(SPACES + "?size=101", 400, "application/problem+json"), 400, "INVALID_PARAMETER");
        assertProblem(request(SPACES + "/" + EXTERIOR + "/map?floorId=", 400, "application/problem+json"),
                400, "INVALID_PARAMETER");
        for (UUID id : List.of(HIDDEN, UUID.randomUUID())) {
            assertProblem(request(SPACES + "/" + id + "/map", 404, "application/problem+json"), 404, "SPACE_NOT_FOUND");
        }
    }

    private static List<Map<String, Object>> snapshot() {
        return transaction.execute(status -> {
            owner.sql("SET LOCAL ROLE navispace_owner").update();
            return owner.sql("""
                    SELECT 'building' AS kind, code AS key, id FROM navispace.building WHERE physical_space_id = :space
                    UNION ALL SELECT 'place', code, id FROM navispace.place WHERE physical_space_id = :space
                    UNION ALL SELECT 'point', cartographic_key, id FROM navispace.navigation_point WHERE physical_space_id = :space
                    UNION ALL SELECT 'segment', cartographic_key, id FROM navispace.navigation_segment WHERE physical_space_id = :space
                    ORDER BY kind, key
                    """).param("space", pilotId).query().listOfRows();
        });
    }

    private static void asOwner(Runnable work) {
        transaction.executeWithoutResult(status -> {
            owner.sql("SET LOCAL ROLE navispace_owner").update();
            work.run();
        });
    }

    private JsonNode map(UUID space, String filter) throws Exception {
        return request(SPACES + "/" + space + "/map" + filter, 200, "application/geo+json");
    }

    private JsonNode request(String path, int expectedStatus, String mediaType) throws Exception {
        String operation = path.startsWith(SPACES + "/") ? "/public/spaces/{spaceId}/map" : "/public/spaces";
        JsonNode responseSpec = contract.path("paths").path(operation).path("get").path("responses")
                .path(Integer.toString(expectedStatus));
        if (responseSpec.has("$ref")) {
            responseSpec = contract.at(responseSpec.path("$ref").stringValue().substring(1));
        }
        assertThat(responseSpec.path("content").has(mediaType)).isTrue();
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .timeout(Duration.ofSeconds(10)).build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as("%s %s", path, response.body()).isEqualTo(expectedStatus);
            assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(value ->
                    assertThat(value.split(";", 2)[0]).isEqualTo(mediaType));
            return JSON.readTree(response.body());
        }
    }

    private static List<String> featureNames(JsonNode map) {
        List<String> names = new ArrayList<>();
        map.path("features").forEach(f -> names.add(f.path("properties").path("name").stringValue()));
        return names;
    }

    private static void assertProblem(JsonNode problem, int status, String code) {
        assertContractFields("Problem", problem);
        assertThat(problem.path("status").intValue()).isEqualTo(status);
        assertThat(problem.path("code").stringValue()).isEqualTo(code);
    }

    private static void assertContractFields(String schemaName, JsonNode response) {
        JsonNode schema = contract.path("components").path("schemas").path(schemaName);
        assertThat(schema.isObject()).isTrue();
        for (JsonNode field : schema.path("required")) {
            assertThat(response.has(field.stringValue())).as("%s.%s", schemaName, field.stringValue()).isTrue();
        }
        if (schema.path("additionalProperties").isBoolean() && !schema.path("additionalProperties").booleanValue()) {
            assertThat(response.propertyNames()).allMatch(schema.path("properties")::has);
        }
    }

    private static UUID id(int suffix) {
        return UUID.fromString("21110000-0000-4000-8000-%012d".formatted(suffix));
    }
}
