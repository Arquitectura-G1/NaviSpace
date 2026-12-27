package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@EnabledIfEnvironmentVariable(named = "NAVI_DISCOVERY_HTTP_TEST_URL", matches = ".+")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=${NAVI_DISCOVERY_HTTP_TEST_URL}")
class DiscoveryLabHttpTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    @LocalServerPort private int port;
    @Autowired private JdbcClient runtime;

    @BeforeEach
    void requireDedicatedDatabaseAndRestrictedReader() {
        assertThat(runtime.sql("SELECT current_database()").query(String.class).single())
                .isEqualTo("navispace_discovery_http_test");
        assertThat(runtime.sql("SELECT current_user").query(String.class).single()).isEqualTo("navispace_runtime");
        assertThat(runtime.sql("""
                SELECT has_table_privilege('navispace.place', 'SELECT')
                    OR has_table_privilege('navispace.navigation_point', 'SELECT')
                    OR has_table_privilege('navispace.place_category', 'SELECT')
                    OR has_table_privilege('navispace.routing_point', 'SELECT')
                """).query(Boolean.class).single()).isFalse();
    }

    @Test
    void labSearchMatchesItsPublicDoorAndKeepsOriginDistinct() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var space = unique(get(client, ""), "code", "TEST-13");
            String path = "/" + UUID.fromString(space.required("id").asString());
            var results = get(client, path + "/search?q=Hidraulica&kind=PLACE");
            assertThat(results.required("items").size()).isOne();
            var lab = unique(results, "name", "Laboratorio de Hidráulica");
            var place = UUID.fromString(lab.required("placeId").asString());
            assertThat(lab.required("id").asString()).isEqualTo(place.toString());
            assertThat(get(client, path + "/search?q=HIDR%C3%81ULICA&kind=PLACE")).isEqualTo(results);
            assertThat(get(client, path + "/search?q=lab-hid&category=laboratorio&kind=PLACE")).isEqualTo(results);
            assertThat(lab.required("navigable").asBoolean()).isTrue();
            assertThat(lab.required("category").asString()).isEqualTo("Laboratorio");
            var points = get(client, path + "/navigation-points");
            assertThat(points.required("items").size()).isEqualTo(2);
            var origin = unique(points, "name", "Entrada de la facultad");
            var door = unique(points, "name", "Puerta de Hidráulica");
            var doorId = UUID.fromString(door.required("id").asString());
            assertThat(doorId).isNotEqualTo(place).isNotEqualTo(UUID.fromString(origin.required("id").asString()));
            assertThat(door.required("placeId").asString()).isEqualTo(place.toString());
            assertThat(get(client, path + "/navigation-points/" + doorId)).isEqualTo(door);
            var unavailable = unique(get(client, path + "/search?q=LAB-OFF"), "code", "LAB-OFF");
            assertThat(unavailable.required("navigable").asBoolean()).isFalse();
            var first = get(client, path + "/search?category=Laboratorio&size=1&page=0");
            var second = get(client, path + "/search?category=Laboratorio&size=1&page=1");
            assertThat(first.at("/page/totalElements").asInt()).isEqualTo(2);
            assertThat(second.at("/page/totalPages").asInt()).isEqualTo(2);
            assertThat(first.at("/items/0")).isEqualTo(lab);
            assertThat(second.at("/items/0")).isEqualTo(unavailable);
        }
    }

    @Test
    void spacesWithoutServiceRecordsDoNotExposePlacesAsServices() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var space = unique(get(client, ""), "code", "TEST-13");
            String path = "/" + UUID.fromString(space.required("id").asString()) + "/search?";
            for (String query : List.of("q=Hidraulica&kind=SERVICE", "category=Laboratorio&kind=SERVICE",
                    "q=sin-coincidencias&kind=PLACE")) {
                var response = get(client, path + query);
                assertThat(response.required("items").isArray()).isTrue();
                assertThat(response.required("items").size()).isZero();
                assertThat(response.required("promotions").size()).isZero();
                assertThat(response.required("page")).isEqualTo(JSON.readTree("""
                        {"page":0,"size":20,"totalElements":0,"totalPages":0}
                        """));
            }
        }
    }

    private static JsonNode unique(JsonNode page, String field, String expected) {
        var matches = StreamSupport.stream(page.required("items").spliterator(), false)
                .filter(item -> expected.equals(item.required(field).asString())).toList();
        assertThat(matches).as(expected).hasSize(1);
        return matches.getFirst();
    }

    private JsonNode get(HttpClient client, String path) throws Exception {
        var uri = URI.create("http://127.0.0.1:" + port + "/api/v1/public/spaces" + path);
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).GET().build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(path).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/json");
        System.out.printf("NAVI-13 synthetic GET %s -> %d %s%n", path, response.statusCode(), response.body());
        return JSON.readTree(response.body());
    }
}
