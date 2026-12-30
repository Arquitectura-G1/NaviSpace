package ec.navispace.navigation;

import static ec.navispace.navigation.SyntheticNavigation.DISCONNECTED;
import static ec.navispace.navigation.SyntheticNavigation.OTHER_SPACE;
import static ec.navispace.navigation.SyntheticNavigation.PUBLIC;
import static ec.navispace.navigation.SyntheticNavigation.STANDARD;
import static ec.navispace.navigation.SyntheticNavigation.VERIFIED_STEP_FREE;
import static ec.navispace.navigation.SyntheticNavigation.id;
import static org.assertj.core.api.Assertions.assertThat;

import ec.navispace.modules.navigation.application.NavigationGraphRepository;
import ec.navispace.modules.navigation.domain.model.NavigationGraph;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.ConnectionType;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Direction;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Place;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Point;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Position;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Scope;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Segment;
import ec.navispace.modules.navigation.domain.model.NavigationGraph.Visibility;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(RouteControllerTest.Fixtures.class)
class RouteControllerTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final UUID SPACE = STANDARD.graph().scope().spaceId();
    private static final UUID VERTICAL_SPACE = id(291);
    private static final UUID HIDDEN_SPACE = id(391);
    private static final UUID UNAVAILABLE_SPACE = id(491);
    private static final UUID ERROR_SPACE = id(492);
    private static JsonNode schemas;

    @LocalServerPort
    private int port;

    @BeforeAll
    static void loadContract() throws IOException {
        try (var source = Files.newBufferedReader(Path.of("../docs/api/openapi.yaml"))) {
            JsonNode contract = JSON.valueToTree(new Yaml().load(source));
            schemas = contract.path("components").path("schemas");
        }
    }

    @Test
    void foundRouteUsesOrderedFeaturesAndContractFields() throws Exception {
        JsonNode result = post(SPACE, request(STANDARD.a().id(), STANDARD.destination().id(), "[]"), 200);
        assertRoute(result, "RouteFound", "ROUTE_FOUND", SPACE, STANDARD.a().id(), STANDARD.destination().id());
        assertThat(result.path("message").stringValue()).isEqualTo("Hay una ruta peatonal disponible.");
        assertThat(result.at("/instructions/0/text").stringValue()).isEqualTo("Sigue el camino.");
        assertThat(result.at("/instructions/1/text").stringValue()).isEqualTo("Utiliza las escaleras.");
        assertThat(result.at("/instructions/2/text").stringValue()).isEqualTo("Has llegado al acceso de tu destino.");
        assertThat(result.path("destinationAccessPointId").stringValue()).isEqualTo(STANDARD.d().id().toString());
        assertThat(result.path("distanceMeters").decimalValue()).isEqualByComparingTo("50");
        JsonNode segments = result.path("segments");
        assertThat(segments.size()).isEqualTo(2);
        assertThat(segments.get(0).path("segmentId").stringValue()).isEqualTo(STANDARD.ab().id().toString());
        assertThat(segments.get(1).path("segmentId").stringValue()).isEqualTo(STANDARD.bd().id().toString());
        assertThat(segments.get(0).path("fromFloorId").isNull()).isTrue();
        assertThat(segments.get(1).path("toFloorId").isNull()).isTrue();

        JsonNode features = result.path("geometry").path("features");
        assertThat(features.size()).isEqualTo(4);
        assertThat(features.get(0).path("properties").path("kind").stringValue()).isEqualTo("ORIGIN");
        assertThat(features.get(1).path("geometry").path("coordinates"))
                .isEqualTo(JSON.readTree("[[0.0,0.0],[0.001,0.0]]"));
        assertThat(features.get(3).path("properties").path("kind").stringValue()).isEqualTo("DESTINATION");
        assertThat(result.path("instructions").get(2).path("kind").stringValue()).isEqualTo("ARRIVAL");
        assertThat(result.path("instructions").get(2).path("segmentId").isNull()).isTrue();
    }

    @Test
    void returnsVerifiedStepFreeRouteOverHttp() throws Exception {
        JsonNode result = post(SPACE, request(STANDARD.a().id(), STANDARD.destination().id(), "[\"STEP_FREE\"]"), 200);
        assertThat(result.path("distanceMeters").decimalValue()).isEqualByComparingTo("60");
        assertThat(result.path("segments").get(1).path("segmentId").stringValue()).isEqualTo(STANDARD.cd().id().toString());
    }

    @Test
    void alreadyAtDestinationUsesZeroDistanceAndAnExplicitInstruction() throws Exception {
        JsonNode result = post(SPACE, request(STANDARD.d().id(), STANDARD.destination().id(), "[]"), 200);
        assertRoute(result, "RouteAlreadyThere", "ALREADY_AT_DESTINATION", SPACE, STANDARD.d().id(), STANDARD.destination().id());
        assertThat(result.path("distanceMeters").decimalValue()).isEqualByComparingTo("0");
        assertThat(result.path("destinationAccessPointId").stringValue()).isEqualTo(STANDARD.d().id().toString());
        assertThat(result.path("segments").isEmpty()).isTrue();
        assertThat(result.path("geometry").path("features").isEmpty()).isTrue();
        JsonNode instructions = result.path("instructions");
        assertThat(instructions.size()).isOne();
        assertThat(instructions.get(0).path("kind").stringValue()).isEqualTo("ALREADY_AT_DESTINATION");
        assertThat(result.path("message").stringValue()).isEqualTo("Ya estás en el acceso de tu destino.");
        assertThat(instructions.get(0).path("text")).isEqualTo(result.path("message"));
    }

    @Test
    void noRouteHasNullArrivalAndNoInventedGeometry() throws Exception {
        UUID space = DISCONNECTED.scope().spaceId();
        JsonNode result = post(space, request(OTHER_SPACE.a().id(), OTHER_SPACE.destination().id(), "[]"), 200);
        assertRoute(result, "RouteUnavailable", "NO_ROUTE", space, OTHER_SPACE.a().id(), OTHER_SPACE.destination().id());
        assertThat(result.path("destinationAccessPointId").isNull()).isTrue();
        assertThat(result.path("distanceMeters").isNull()).isTrue();
        assertThat(result.path("segments").isEmpty()).isTrue();
        assertThat(result.path("geometry").path("features").isEmpty()).isTrue();
        assertThat(result.path("instructions").isEmpty()).isTrue();
        assertThat(result.path("message").stringValue()).isEqualTo("No hay una ruta peatonal disponible.");
        JsonNode stepFree = post(space, request(OTHER_SPACE.a().id(), OTHER_SPACE.destination().id(), "[\"STEP_FREE\"]"), 200);
        assertThat(stepFree.path("status").stringValue()).isEqualTo("NO_ROUTE");
        assertThat(stepFree.path("message").stringValue())
                .isEqualTo("No hay una ruta disponible con acceso sin escalones verificado.");
    }

    @Test
    void verticalTraversalUsesAPointAndOrientedLevelMetadata() throws Exception {
        JsonNode result = post(VERTICAL_SPACE, request(id(201), id(209), "[\"STEP_FREE\"]"), 200);
        assertRoute(result, "RouteFound", "ROUTE_FOUND", VERTICAL_SPACE, id(201), id(209));
        JsonNode segment = result.path("segments").get(0);
        assertThat(segment.path("fromPointId").stringValue()).isEqualTo(id(201).toString());
        assertThat(segment.path("toPointId").stringValue()).isEqualTo(id(202).toString());
        assertThat(segment.path("fromFloorId").stringValue()).isEqualTo(id(231).toString());
        assertThat(segment.path("toFloorId").stringValue()).isEqualTo(id(232).toString());
        JsonNode features = result.path("geometry").path("features");
        assertThat(features.size()).isEqualTo(3);
        assertThat(features.get(1).path("geometry").path("type").stringValue()).isEqualTo("Point");
        assertThat(features.get(1).path("properties").path("kind").stringValue()).isEqualTo("TRANSITION");
        assertThat(features.get(1).path("properties").path("floorId").stringValue()).isEqualTo(id(231).toString());
        assertThat(features.get(1).path("properties").path("toFloorId").stringValue()).isEqualTo(id(232).toString());
        assertThat(result.path("instructions").get(0).path("kind").stringValue()).isEqualTo("CHANGE_LEVEL");
        assertThat(result.at("/instructions/0/text").stringValue()).isEqualTo("Cambia de nivel. Toma el ascensor.");
    }

    @Test
    void malformedJsonUuidsAndRequestFieldsReturnBadRequest() throws Exception {
        String valid = request(STANDARD.a().id(), STANDARD.destination().id(), "[]");
        for (String malformed : List.of("", "{", valid + " true", "[]", "null",
                valid.replace(STANDARD.a().id().toString(), "1-2-3-4-5"),
                valid.replace(STANDARD.destination().id().toString(), "invalid"),
                valid.replace("[]", "null"), valid.replace("[]", "[5]"),
                valid.replace(",\"mobilityCodes\":[]", ""),
                valid.replace("[]}", "[],\"extra\":true}"), valid.replace("[]}", "[],\"mobilityCodes\":[]}"))) {
            assertProblem(post(SPACE, malformed, 400), 400, "INVALID_ROUTE_REQUEST");
        }
        assertProblem(post("1-2-3-4-5", valid, "application/json", 400), 400, "INVALID_ROUTE_REQUEST");
    }

    @Test
    void unsupportedRequestMediaTypeReturnsProblem() throws Exception {
        assertProblem(post(SPACE.toString(), request(STANDARD.a().id(), STANDARD.destination().id(), "[]"),
                "text/plain", 415), 415, "UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void unsupportedMobilityAndCrossSpaceReferencesReturnUnprocessableContent() throws Exception {
        for (String criteria : List.of("[\"WHEELCHAIR\"]", "[\"STEP_FREE\",\"STEP_FREE\"]")) {
            assertProblem(post(SPACE, request(STANDARD.a().id(), STANDARD.destination().id(), criteria), 422),
                    422, "UNSUPPORTED_MOBILITY_CRITERIA");
        }
        JsonNode rejected = post(SPACE, request(OTHER_SPACE.a().id(), STANDARD.destination().id(), "[]"), 422);
        assertProblem(rejected, 422, "INVALID_ROUTE_SELECTION");
        assertThat(rejected.toString()).doesNotContain(OTHER_SPACE.a().id().toString());
        assertProblem(post(SPACE, request(STANDARD.a().id(), OTHER_SPACE.destination().id(), "[]"), 422),
                422, "INVALID_ROUTE_SELECTION");
    }

    @Test
    void missingAndHiddenSpacesAreIndistinguishable() throws Exception {
        String request = request(STANDARD.a().id(), STANDARD.destination().id(), "[]");
        JsonNode missing = post(id(999), request, 404);
        JsonNode hidden = post(HIDDEN_SPACE, request, 404);
        assertProblem(missing, 404, "SPACE_NOT_FOUND");
        assertProblem(hidden, 404, "SPACE_NOT_FOUND");
        assertThat(hidden.path("detail")).isEqualTo(missing.path("detail"));
    }

    @Test
    void unavailableRepositoryReturnsServiceUnavailable() throws Exception {
        assertProblem(post(UNAVAILABLE_SPACE, request(STANDARD.a().id(), STANDARD.destination().id(), "[]"), 503),
                503, "ROUTING_UNAVAILABLE");
    }

    @Test
    void unexpectedFailureReturnsASanitizedProblem() throws Exception {
        JsonNode error = post(ERROR_SPACE, request(STANDARD.a().id(), STANDARD.destination().id(), "[]"), 500);
        assertProblem(error, 500, "ROUTING_ERROR");
        assertThat(error.toString()).doesNotContain("Internal test failure");
    }

    private static String request(UUID origin, UUID destination, String mobility) {
        return "{\"originPointId\":\"%s\",\"destinationPlaceId\":\"%s\",\"mobilityCodes\":%s}"
                .formatted(origin, destination, mobility);
    }

    private JsonNode post(UUID space, String body, int expectedStatus) throws Exception {
        return post(space.toString(), body, "application/json", expectedStatus);
    }

    private JsonNode post(String space, String body, String requestMediaType, int expectedStatus) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            URI uri = URI.create("http://127.0.0.1:" + port + "/api/v1/public/spaces/" + space + "/routes/calculate");
            HttpResponse<String> response = client.send(HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(10)).header("Content-Type", requestMediaType)
                    .header("Accept", "application/json, application/problem+json")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as("HTTP response: %s", response.body()).isEqualTo(expectedStatus);
            assertThat(response.headers().firstValue("Content-Type"))
                    .hasValue(expectedStatus == 200 ? "application/json" : "application/problem+json");
            assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
            return JSON.readTree(response.body());
        }
    }

    private static void assertRoute(JsonNode body, String schema, String status, UUID space, UUID origin, UUID place) {
        assertFields(schema, body);
        assertThat(body.path("status").stringValue()).isEqualTo(status);
        assertThat(body.path("spaceId").stringValue()).isEqualTo(space.toString());
        assertThat(body.path("originPointId").stringValue()).isEqualTo(origin.toString());
        assertThat(body.path("destinationPlaceId").stringValue()).isEqualTo(place.toString());
        assertThat(body.path("estimated").booleanValue()).isTrue();
        assertThat(Instant.parse(body.path("calculatedAt").stringValue())).isNotNull();
        assertThat(body.path("message").stringValue()).isNotBlank();
        assertFields("RouteFeatureCollection", body.path("geometry"));
        assertThat(body.path("geometry").path("type").stringValue()).isEqualTo("FeatureCollection");
        body.path("segments").forEach(segment -> assertFields("RouteSegment", segment));
        body.path("instructions").forEach(instruction -> assertFields("RouteInstruction", instruction));
        body.path("geometry").path("features").forEach(feature -> {
            assertFields("RouteFeature", feature);
            assertFields("RouteFeatureProperties", feature.path("properties"));
            assertThat(feature.path("type").stringValue()).isEqualTo("Feature");
            JsonNode geometry = feature.path("geometry");
            assertThat(geometry.path("type").stringValue()).isIn("Point", "LineString");
            assertFields(geometry.path("type").stringValue(), geometry);
        });
    }

    private static void assertProblem(JsonNode body, int status, String code) {
        assertFields("Problem", body);
        assertThat(body.path("status").intValue()).isEqualTo(status);
        assertThat(body.path("code").stringValue()).isEqualTo(code);
        assertThat(body.path("type").stringValue()).isEqualTo("urn:navispace:problem:"
                + code.toLowerCase(java.util.Locale.ROOT).replace('_', '-'));
        var expected = switch (code) {
            case "INVALID_ROUTE_REQUEST" -> List.of("Solicitud de ruta no válida",
                    "Revisa los datos de la solicitud de ruta.");
            case "UNSUPPORTED_MEDIA_TYPE" -> List.of("Formato no admitido",
                    "Envía la solicitud de ruta en formato application/json.");
            case "UNSUPPORTED_MOBILITY_CRITERIA" -> List.of("Criterios de movilidad no admitidos",
                    "Los criterios de movilidad seleccionados no están disponibles.");
            case "SPACE_NOT_FOUND" -> List.of("Espacio no encontrado",
                    "No se encontró el espacio solicitado.");
            case "INVALID_ROUTE_SELECTION" -> List.of("Origen o destino no válido",
                    "Selecciona un origen y un destino válidos para este espacio.");
            case "ROUTING_UNAVAILABLE" -> List.of("Cálculo de rutas no disponible",
                    "El cálculo de rutas no está disponible por el momento. Inténtalo más tarde.");
            case "ROUTING_ERROR" -> List.of("Error al calcular la ruta",
                    "No se pudo calcular la ruta. Vuelve a intentarlo.");
            default -> throw new AssertionError("Unexpected problem code " + code);
        };
        assertThat(List.of(body.path("title").stringValue(), body.path("detail").stringValue())).isEqualTo(expected);
        assertThat(body.path("instance").stringValue()).startsWith("urn:uuid:");
    }

    private static void assertFields(String schemaName, JsonNode body) {
        JsonNode schema = schemas.path(schemaName);
        assertThat(schema.isObject()).isTrue();
        assertThat(body.isObject()).as(schemaName).isTrue();
        schema.path("required").forEach(field -> assertThat(body.has(field.stringValue()))
                .as("%s.%s", schemaName, field.stringValue()).isTrue());
        if (!schema.path("additionalProperties").asBoolean(true)) {
            assertThat(body.propertyNames()).allMatch(schema.path("properties")::has);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Fixtures {
        @Bean
        @Primary
        NavigationGraphRepository testGraphRepository() {
            NavigationGraph hidden = new NavigationGraph(new Scope(id(390), HIDDEN_SPACE),
                    new Visibility(true, true, true), List.of(), List.of(), List.of());
            Map<UUID, NavigationGraph> graphs = Map.of(SPACE, STANDARD.graph(), DISCONNECTED.scope().spaceId(), DISCONNECTED,
                    VERTICAL_SPACE, verticalGraph(), HIDDEN_SPACE, hidden);
            return spaceId -> {
                if (spaceId.equals(ERROR_SPACE)) {
                    throw new IllegalStateException("Internal test failure");
                }
                if (spaceId.equals(UNAVAILABLE_SPACE)) {
                    throw new NavigationGraphRepository.Unavailable();
                }
                return Optional.ofNullable(graphs.get(spaceId));
            };
        }

        private static NavigationGraph verticalGraph() {
            Scope scope = new Scope(id(290), VERTICAL_SPACE);
            Place place = new Place(id(209), scope, id(232), PUBLIC, true);
            Point origin = new Point(id(201), scope, id(231), null, new Position(0, 0), PUBLIC);
            Point access = new Point(id(202), scope, id(232), place.id(), new Position(0.001, 0), PUBLIC);
            Segment elevator = new Segment(id(211), scope, access.id(), origin.id(), Direction.REVERSE, ConnectionType.ELEVATOR,
                    4_125, List.of(access.position(), origin.position()), PUBLIC, true, true, false, false, VERIFIED_STEP_FREE);
            return new NavigationGraph(scope, PUBLIC, List.of(origin, access), List.of(place), List.of(elevator));
        }
    }
}
