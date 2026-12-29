package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.modules.spatial.application.PilotImport;
import ec.navispace.modules.spatial.infrastructure.PilotGeoJson;
import ec.navispace.modules.spatial.infrastructure.PostgisPilotWriter;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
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
class RoutingPostgisTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    @LocalServerPort private int port;
    @Autowired private JdbcClient runtime;
    private JdbcClient writer;
    private TransactionTemplate transaction;
    private boolean seeded;

    @BeforeEach
    void seed() throws IOException {
        assertThat(runtime.sql("SELECT current_setting('navispace.routing_fixture', true)")
                .query(String.class).optional()).contains("disposable");
        var source = new DriverManagerDataSource(System.getenv("NAVI_TEST_JDBC_URL"), "navispace_migrator",
                Files.readString(Path.of(System.getenv("NAVI_TEST_MIGRATOR_PASSWORD_FILE"))).stripTrailing());
        writer = JdbcClient.create(source);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
        owner(() -> {
            new ResourceDatabasePopulator(new ClassPathResource("navi-15-synthetic.sql")).execute(source);
            return true;
        });
        seeded = true;
    }

    @AfterEach
    void removeOnlyInsertedFixture() {
        if (!seeded) return;
        owner(() -> {
            var spaces = List.of(id(11), id(12), id(13));
            writer.sql("""
                    DELETE FROM navispace.segment_mobility WHERE segment_id IN
                    (SELECT id FROM navispace.navigation_segment WHERE physical_space_id IN (:spaces))
                    """).param("spaces", spaces).update();
            for (String table : List.of("navigation_segment", "navigation_point", "place_category", "place", "floor", "building")) {
                writer.sql("DELETE FROM navispace." + table + " WHERE physical_space_id IN (:spaces)")
                        .param("spaces", spaces).update();
            }
            writer.sql("DELETE FROM navispace.physical_space WHERE id IN (:spaces)").param("spaces", spaces).update();
            return writer.sql("DELETE FROM navispace.organization WHERE id IN (:ids)")
                    .param("ids", List.of(id(1), id(2))).update();
        });
    }

    @Test
    void runtimeHasOnlyScopedReadAccess() {
        assertThat(runtime.sql("SELECT current_user").query(String.class).single()).isEqualTo("navispace_runtime");
        for (String table : List.of("navigation_point", "navigation_segment", "segment_mobility", "place",
                "visible_place", "visible_floor", "routing_point")) {
            assertThatThrownBy(() -> runtime.sql("SELECT count(*) FROM navispace." + table).query(Long.class).single())
                    .isInstanceOf(DataAccessException.class).rootCause()
                    .isInstanceOfSatisfying(java.sql.SQLException.class, error ->
                            assertThat(error.getSQLState()).isEqualTo("42501"));
        }
        assertThat(runtime.sql("""
                SELECT id FROM navispace.navigation_graph(:space) WHERE kind = 'SEGMENT'
                """).param("space", id(11)).query(UUID.class).list())
                .containsExactlyInAnyOrder(id(41), id(42), id(43), id(44), id(45));
        assertThat(runtime.sql("""
                SELECT id FROM navispace.public_selectable_point WHERE physical_space_id = :space
                """).param("space", id(11)).query(UUID.class).list())
                .containsExactlyInAnyOrder(id(31), id(32), id(33), id(34), id(35), id(40));
    }

    @Test
    void discoveryAndRoutingRequireAnAccessButKeepJunctionsTraversable() throws Exception {
        owner(() -> {
            writer.sql("""
                    INSERT INTO navispace.place_category
                        (place_id, organization_id, physical_space_id, category, directory_reference, validation_status, validated_at)
                    SELECT id, organization_id, physical_space_id, 'Test', 'Synthetic directory', 'VALIDATED', now()
                    FROM navispace.place WHERE id = :place
                    """).param("place", id(23)).update();
            writer.sql("UPDATE navispace.navigation_point SET point_role = 'ENTRY' WHERE id = :point")
                    .param("point", id(35)).update();
            return writer.sql("UPDATE navispace.navigation_point SET place_id = :place WHERE id = :point")
                    .param("place", id(23)).param("point", id(32)).update();
        });
        var navigable = runtime.sql("SELECT navigable FROM navispace.public_search_item WHERE id = :place")
                .param("place", id(23)).query(Boolean.class);
        assertThat(navigable.single()).isFalse();
        // B is a reachable junction. It remains usable as an origin and as an intermediate node.
        assertThat(route(31, 21, false).at("/segments/0/toPointId").asString()).isEqualTo(id(32).toString());
        assertThat(route(32, 21, false).path("distanceMeters").doubleValue()).isEqualTo(30);
        assertThat(post(id(11), body(id(31), id(23), false), 422).path("code").asString())
                .isEqualTo("INVALID_ROUTE_SELECTION");
        post(id(11), body(id(32), id(23), false), 422);

        // E is now a valid destination, but there is no path from A to E.
        owner(() -> writer.sql("UPDATE navispace.navigation_point SET point_role = 'ACCESS' WHERE id = :point")
                .param("point", id(35)).update());
        assertThat(navigable.single()).isTrue();
        assertThat(route(31, 23, false).path("status").asString()).isEqualTo("NO_ROUTE");
        assertThat(route(35, 23, false).path("status").asString()).isEqualTo("ALREADY_AT_DESTINATION");

        owner(() -> writer.sql("UPDATE navispace.navigation_point SET point_role = 'ACCESS' WHERE id = :point")
                .param("point", id(32)).update());
        var result = route(31, 23, false);
        assertThat(result.path("destinationAccessPointId").asString()).isEqualTo(id(32).toString());
        assertThat(result.path("distanceMeters").doubleValue()).isEqualTo(20);
    }

    @Test
    void shortestRouteUsesOrderedSegmentsAndClosestAccess() throws Exception {
        var result = route(31, 21, false);
        assertThat(result.path("status").asString()).isEqualTo("ROUTE_FOUND");
        assertThat(result.path("distanceMeters").doubleValue()).isEqualTo(50);
        assertThat(result.at("/segments/0/segmentId").asString()).isEqualTo(id(41).toString());
        assertThat(result.at("/segments/1/segmentId").asString()).isEqualTo(id(42).toString());
        assertThat(result.path("destinationAccessPointId").asString()).isEqualTo(id(34).toString());
        owner(() -> writer.sql("""
                UPDATE navispace.navigation_segment
                SET connection_type = CASE WHEN id = :first THEN 'CORRIDOR' ELSE 'DOORWAY' END
                WHERE id IN (:first, :second)
                """).param("first", id(41)).param("second", id(42)).update());
        var indoor = route(31, 21, false);
        assertThat(indoor.at("/instructions/0/text").asString()).isEqualTo("Sigue por el pasillo.");
        assertThat(indoor.at("/instructions/1/text").asString()).isEqualTo("Cruza la puerta.");
        changeLength(45, "49.999");
        var closer = route(31, 21, false);
        assertThat(closer.path("destinationAccessPointId").asString()).isEqualTo(id(40).toString());
        assertThat(closer.path("distanceMeters").decimalValue()).isEqualByComparingTo("49.999");
        assertThat(closer.at("/instructions/0/text").asString())
                .isEqualTo("Continúa hasta el siguiente punto de navegación.");
    }

    @Test
    void verifiedAlternativeReversesStoredGeometryAndRejectsUnknownMobility() throws Exception {
        var result = route(31, 21, true);
        assertThat(result.path("distanceMeters").doubleValue()).isEqualTo(60);
        assertThat(result.at("/segments/0/segmentId").asString()).isEqualTo(id(43).toString());
        assertThat(result.at("/segments/1/segmentId").asString()).isEqualTo(id(44).toString());
        assertThat(result.at("/instructions/1/text").asString()).isEqualTo("Utiliza la rampa.");
        assertThat(result.at("/geometry/features/1/geometry/coordinates").toString())
                .isEqualTo("[[0.0,0.0],[0.0,0.001]]");
        owner(() -> writer.sql("""
                UPDATE navispace.segment_mobility SET compatibility_status = 'UNKNOWN'
                WHERE segment_id = :id
                """).param("id", id(43)).update());
        assertThat(route(31, 21, true).path("status").asString()).isEqualTo("NO_ROUTE");
    }

    @Test
    void directionAndTiesAreStable() throws Exception {
        assertThat(route(34, 22, false).path("distanceMeters").doubleValue()).isEqualTo(60);
        changeLength(44, "15.000");
        for (int i = 0; i < 3; i++) {
            assertThat(route(31, 21, false).at("/segments/0/segmentId").asString()).isEqualTo(id(41).toString());
        }
    }

    @Test
    void validZeroDistanceAndDisconnectedSelectionsRemainDistinct() throws Exception {
        var arrival = route(34, 21, false);
        assertThat(arrival.path("status").asString()).isEqualTo("ALREADY_AT_DESTINATION");
        assertThat(arrival.path("distanceMeters").decimalValue()).isZero();
        var disconnected = route(31, 23, false);
        assertThat(disconnected.path("status").asString()).isEqualTo("NO_ROUTE");
        assertThat(disconnected.path("distanceMeters").isNull()).isTrue();
        assertThat(disconnected.at("/geometry/features").size()).isZero();
    }

    @Test
    void foreignHiddenAndInvalidSelectionsDoNotLeakData() throws Exception {
        for (int point : List.of(36, 37, 38, 39)) {
            assertThat(post(id(11), body(id(point), id(21), false), 422).path("code").asString())
                    .isEqualTo("INVALID_ROUTE_SELECTION");
        }
        for (int place : List.of(24, 25)) post(id(11), body(id(31), id(place), false), 422);
        for (int space : List.of(13, 99)) post(id(space), body(id(31), id(21), false), 404);
        post(id(11), "{}", 400);
    }

    @Test
    void verticalTransitionRequiresVisibleBuildingAndFloorWithoutInventingALine() throws Exception {
        owner(() -> {
            writer.sql("""
                    INSERT INTO navispace.building (id, physical_space_id, name, is_published, is_available)
                    VALUES (:building, :space, 'Test building', true, true)
                    """).param("building", id(51)).param("space", id(11)).update();
            writer.sql("""
                    INSERT INTO navispace.floor
                        (id, physical_space_id, building_id, level_code, name, sort_order, is_published, is_available)
                    VALUES (:floor, :space, :building, '1', 'Test level', 1, true, true)
                    """).param("floor", id(52)).param("space", id(11)).param("building", id(51)).update();
            writer.sql("UPDATE navispace.place SET floor_id = :floor, place_type = 'INDOOR' WHERE id = :place")
                    .param("floor", id(52)).param("place", id(21)).update();
            writer.sql("UPDATE navispace.navigation_point SET floor_id = :floor WHERE place_id = :place")
                    .param("floor", id(52)).param("place", id(21)).update();
            return writer.sql("UPDATE navispace.navigation_segment SET geometry = NULL WHERE id = :edge")
                    .param("edge", id(42)).update();
        });
        var result = route(32, 21, false);
        assertThat(result.at("/segments/0/toFloorId").asString()).isEqualTo(id(52).toString());
        assertThat(result.at("/instructions/0/kind").asString()).isEqualTo("CHANGE_LEVEL");
        assertThat(result.at("/instructions/0/text").asString()).isEqualTo("Cambia de nivel. Utiliza las escaleras.");
        assertThat(result.at("/geometry/features/1/geometry/type").asString()).isEqualTo("Point");
        assertThat(result.path("geometry").toString()).doesNotContain("LineString");
        owner(() -> writer.sql("UPDATE navispace.building SET publication_restricted = true WHERE id = :id")
                .param("id", id(51)).update());
        post(id(11), body(id(32), id(21), false), 422);
        assertThat(runtime.sql("SELECT id FROM navispace.public_selectable_point WHERE floor_id = :floor")
                .param("floor", id(52)).query(UUID.class).list()).isEmpty();
    }

    @Test
    void pilotRemainsProvisional() throws Exception {
        var importer = new PilotImport(new PostgisPilotWriter(writer, transaction));
        var result = importer.load(PilotGeoJson.read(Path.of("../data/pilot/uce-fica")));
        UUID space = result.spaceId();
        assertThat(result).isEqualTo(new PilotImport.Result(space, 11, 7, 6));
        UUID entrance = owner(() -> writer.sql("""
                SELECT id FROM navispace.navigation_point
                WHERE physical_space_id = :space AND cartographic_key = 'entrada-facultad'
                """).param("space", space).query(UUID.class).single());
        UUID lab = owner(() -> writer.sql("""
                SELECT p.id FROM navispace.navigation_point a JOIN navispace.place p ON p.id = a.place_id
                WHERE a.physical_space_id = :space AND a.cartographic_key = 'acceso-hidraulica'
                  AND p.code = 'lab-hidraulica' AND NOT p.navigation_enabled
                """).param("space", space).query(UUID.class).single());
        assertThat(owner(() -> writer.sql("""
                SELECT sum(e.length_m) FROM navispace.navigation_segment e
                JOIN navispace.navigation_point a ON a.id = e.from_point_id
                JOIN navispace.navigation_point b ON b.id = e.to_point_id
                WHERE e.physical_space_id = :space AND NOT e.navigation_enabled AND NOT e.transitability_verified
                  AND e.verification_status = 'UNVERIFIED' AND e.direction = 'BIDIRECTIONAL'
                  AND public.ST_Equals(public.ST_StartPoint(e.geometry), a.location)
                  AND public.ST_Equals(public.ST_EndPoint(e.geometry), b.location)
                  AND e.length_m = round(public.ST_Length(e.geometry::public.geography)::numeric, 3)
                """).param("space", space).query(java.math.BigDecimal.class).single())).isEqualByComparingTo("279.403");
        post(space, body(entrance, lab, false), 422);
    }

    private <T> T owner(Supplier<T> action) {
        return transaction.execute(status -> {
            writer.sql("SET LOCAL ROLE navispace_owner").update();
            return action.get();
        });
    }

    private void changeLength(int segment, String meters) {
        owner(() -> writer.sql("UPDATE navispace.navigation_segment SET length_m = :length WHERE id = :id")
                .param("length", new java.math.BigDecimal(meters)).param("id", id(segment)).update());
    }

    private static UUID id(int number) {
        return UUID.fromString("15000000-0000-4000-8000-%012d".formatted(number));
    }

    private JsonNode route(int origin, int destination, boolean stepFree) throws Exception {
        return post(id(11), body(id(origin), id(destination), stepFree), 200);
    }

    private static String body(UUID origin, UUID destination, boolean stepFree) {
        return """
                {"originPointId":"%s","destinationPlaceId":"%s","mobilityCodes":%s}
                """.formatted(origin, destination, stepFree ? "[\"STEP_FREE\"]" : "[]");
    }

    private JsonNode post(UUID space, String payload, int status) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port
                        + "/api/v1/public/spaces/" + space + "/routes/calculate"))
                .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
        try (var client = HttpClient.newHttpClient()) {
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(response.headers().firstValue("Content-Type"))
                    .contains(status == 200 ? "application/json" : "application/problem+json");
            return JSON.readTree(response.body());
        }
    }
}
