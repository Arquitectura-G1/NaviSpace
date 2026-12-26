package ec.navispace.comparison;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ContractParityTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Path CONTRACT = Path.of("../docs/api/openapi.yaml");
    private static final List<String> OPERATIONS = List.of("listPublicSpaces", "getPublishedMap",
            "listSelectablePoints", "resolvePublicPoint", "searchPublishedCatalog", "calculateRoute");

    @Test
    void publicOperationsRemainUnauthenticatedAndPreserveResultTypes() throws Exception {
        JsonNode spec = JSON.valueToTree(new Yaml().load(Files.readString(CONTRACT)));
        var found = new java.util.HashSet<String>();
        for (var path : spec.path("paths")) {
            for (var operation : path) {
                String id = operation.path("operationId").asString("");
                if (!OPERATIONS.contains(id)) continue;
                assertTrue(found.add(id), id);
                assertEquals(JSON.createArrayNode(), operation.path("security"), id);
                assertTrue(operation.path("responses").has("200"), id);
                if (id.equals("calculateRoute")) {
                    assertTrue(operation.path("responses").has("422"));
                    assertEquals("#/components/schemas/RouteResult", operation.at(
                            "/responses/200/content/application~1json/schema/$ref").asString());
                }
            }
        }
        assertEquals(java.util.Set.copyOf(OPERATIONS), found);
        assertEquals(3, spec.at("/components/schemas/RouteResult/oneOf").size());
    }

    private static JsonNode comparable(JsonNode response) {
        assertTrue(response.path("status").isInt());
        assertTrue(response.path("body").isObject());
        var copy = response.deepCopy();
        var body = copy.path("body");
        if (body.has("calculatedAt")) {
            OffsetDateTime.parse(body.path("calculatedAt").asString());
            ((tools.jackson.databind.node.ObjectNode) body).remove("calculatedAt");
        }
        return copy;
    }

    static void compare(JsonNode before, JsonNode after) {
        assertTrue(before.isObject() && !before.isEmpty());
        assertEquals(before.propertyNames(), after.propertyNames());
        for (String scenario : before.propertyNames()) {
            assertEquals(comparable(before.path(scenario)), comparable(after.path(scenario)), scenario);
        }
    }

    @Test
    void detectsChangesInOrderStatusAndCoverage() {
        var baseline = JSON.readTree("""
                {"search":{"status":200,"body":{"items":[1,2]}}}
                """);
        compare(baseline, baseline.deepCopy());
        for (String change : List.of("{}", "{\"search\":{\"status\":404,\"body\":{\"items\":[1,2]}}}",
                "{\"search\":{\"status\":200,\"body\":{\"items\":[2,1]}}}")) {
            assertThrows(AssertionError.class, () -> compare(baseline, JSON.readTree(change)));
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "NAVI_PARITY_DIR", matches = ".+")
    void compareRecordedExecutionsWithIdenticalFixtures() throws Exception {
        Path dir = Path.of(System.getenv("NAVI_PARITY_DIR"));
        assertEquals(-1, Files.mismatch(CONTRACT, dir.resolve("v2-openapi.yaml")));
        var v1 = JSON.readTree(Files.readString(dir.resolve("v1.json")));
        var v2 = JSON.readTree(Files.readString(dir.resolve("v2.json")));
        for (String id : OPERATIONS) {
            assertTrue(v1.has(id), id);
            assertEquals(200, v1.path(id).path("status").asInt());
        }
        for (var expected : Map.of("calculateRoute", "ROUTE_FOUND", "disconnected", "NO_ROUTE",
                "samePoint", "ALREADY_AT_DESTINATION").entrySet()) {
            var result = v1.path(expected.getKey());
            assertEquals(200, result.path("status").asInt());
            assertEquals(expected.getValue(), result.at("/body/status").asString());
        }
        assertEquals(422, v1.at("/invalidSelection/status").asInt());
        compare(v1, v2);
    }
}
