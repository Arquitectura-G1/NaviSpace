package ec.navispace.comparison;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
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
    private static final String V1_SPEC = "ff82c8aeccdf9dc79ad5157007256546ee2bf25c8498afe509702fc4aee371db";

    private static void verifyDigest(Path file, String expected) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
        assertEquals(expected, HexFormat.of().formatHex(digest), file.toString());
    }

    // The public NAVI-10 inputs at the V1 baseline, independent of the captured HTTP output.
    private static final Map<String, String> PILOT = Map.of(
            "buildings.geojson", "3c4b7ca6b6b54c419146dae6f5b8e83e966fe8cf4a69eb2f3277acfb2274767a",
            "edges.geojson", "9543d5cf4b7838e098c98ff77898c74f1b646a81e21d07e72fe23ee10ba4d204",
            "points.geojson", "410a52df3bf7c6d8689252972e5953ced7748b0cc0ce2ef01cbc4485ed3405cc");
    private static final List<String> OPERATIONS = List.of("listPublicSpaces", "getPublishedMap",
            "listSelectablePoints", "resolvePublicPoint", "searchPublishedCatalog", "calculateRoute");

    @Test
    void publicOperationsRemainUnauthenticatedAndPreserveResultTypes() throws Exception {
        verifyDigest(CONTRACT, V1_SPEC);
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
        if (response.path("status").asInt() == 422) {
            String instance = body.path("instance").asString("");
            assertTrue(instance.startsWith("urn:uuid:"));
            assertEquals(instance, "urn:uuid:" + java.util.UUID.fromString(instance.substring(9)));
            ((tools.jackson.databind.node.ObjectNode) body).remove("instance");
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
        for (var input : PILOT.entrySet()) {
            for (String run : List.of("v1", "v2")) {
                Path file = dir.resolve(run).resolve(input.getKey());
                verifyDigest(file, input.getValue());
            }
        }
        for (String run : List.of("v1", "v2")) {
            verifyDigest(dir.resolve(run).resolve("openapi.yaml"), V1_SPEC);
        }
        var v1 = JSON.readTree(Files.readString(dir.resolve("v1.json")));
        var v2 = JSON.readTree(Files.readString(dir.resolve("v2.json")));
        for (String id : OPERATIONS) {
            assertTrue(v1.has(id), id);
            assertEquals(200, v1.path(id).path("status").asInt());
        }
        for (var expected : Map.of("calculateRoute", "ROUTE_FOUND", "disconnected", "NO_ROUTE",
                "stepFree", "NO_ROUTE", "samePoint", "ALREADY_AT_DESTINATION").entrySet()) {
            var result = v1.path(expected.getKey());
            assertEquals(200, result.path("status").asInt());
            assertEquals(expected.getValue(), result.at("/body/status").asString());
        }
        assertEquals(422, v1.at("/invalidSelection/status").asInt());
        assertEquals("INVALID_ROUTE_SELECTION", v1.at("/invalidSelection/body/code").asString());
        compare(v1, v2);
    }
}
