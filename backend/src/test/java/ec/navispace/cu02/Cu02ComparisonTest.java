package ec.navispace.cu02;

import ec.navispace.cu02.Scenario.*;
import com.sun.net.httpserver.HttpServer;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.json.JsonMapper;

import static ec.navispace.cu02.Scenario.Mobility.*;
import static org.junit.jupiter.api.Assertions.*;

class Cu02ComparisonTest {
    static UUID id(long n) {
        return new UUID(0x4000L, Long.MIN_VALUE + n);
    }

    private static final UUID SPACE = id(1), LAB = id(2), ISLAND = id(3);
    private static final UUID A = id(10), B = id(11), C = id(12), D = id(13), E = id(14);
    private static final Set<UUID> POINTS = Set.of(A, B, C, D, E);

    private static Edge edge(long key, UUID from, UUID to, long mm, Mobility mobility) {
        return new Edge(id(key), from, to, mm, true, true, false, false, mobility);
    }

    private static final List<Edge> EDGES = List.of(
            edge(20, A, B, 12000, INCOMPATIBLE), edge(21, B, D, 8000, UNKNOWN),
            edge(22, A, C, 18000, COMPATIBLE), edge(23, C, D, 16000, COMPATIBLE));

    private static InMemoryNetwork network(List<Edge> edges) {
        return new InMemoryNetwork(Map.of(
                new InMemoryNetwork.Key(SPACE, LAB), new Snapshot(POINTS, Set.of(D), edges),
                new InMemoryNetwork.Key(SPACE, ISLAND), new Snapshot(POINTS, Set.of(E), edges)));
    }

    private record Case(Scenario request, Outcome expected) {}

    private static final Outcome INVALID = new Outcome(422, "INVALID_ROUTE_SELECTION", null, null, List.of());
    private static final Outcome NONE = new Outcome(200, "NO_ROUTE", null, null, List.of());
    private static final List<Case> CASES = List.of(
            new Case(new Scenario(SPACE, A, LAB, false),
                    new Outcome(200, "ROUTE_FOUND", D, 20000L, List.of(id(20), id(21)))),
            new Case(new Scenario(SPACE, A, LAB, true),
                    new Outcome(200, "ROUTE_FOUND", D, 34000L, List.of(id(22), id(23)))),
            new Case(new Scenario(SPACE, B, LAB, true), NONE),
            new Case(new Scenario(SPACE, D, LAB, false),
                    new Outcome(200, "ALREADY_AT_DESTINATION", D, 0L, List.of())),
            new Case(new Scenario(SPACE, A, ISLAND, false), NONE),
            new Case(new Scenario(SPACE, id(99), LAB, false), INVALID),
            new Case(new Scenario(SPACE, A, id(99), false), INVALID));

    private static void check(RouteProbe adapter) throws Exception {
        for (Case example : CASES) {
            assertEquals(example.expected(), adapter.calculate(example.request()), example.request().toString());
        }
    }

    @Test
    void sameCasesWithTwoReaderImplementations() throws Exception {
        var memory = network(EDGES);
        check(new ProductionRoute(memory));
        NetworkReader reversed = (space, place) -> {
            Snapshot s = memory.read(space, place);
            return s == null ? null : new Snapshot(s.points(), s.accesses(), s.edges().reversed());
        };
        check(new ProductionRoute(reversed));
        assertNull(memory.read(id(99), LAB));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "NAVI_TEST_JDBC_URL", matches = ".+")
    void sameCasesAgainstMemoryAndReadOnlyPostgisFixture() throws Exception {
        var source = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                System.getenv("NAVI_TEST_JDBC_URL"), "navispace_runtime", System.getenv("NAVI_TEST_DB_PASSWORD"));
        var spatial = new PostgisFixtureNetwork(org.springframework.jdbc.core.simple.JdbcClient.create(source));
        var memory = new ProductionRoute(network(EDGES));
        var database = new ProductionRoute(spatial);
        check(memory);
        check(database);
        assertNull(spatial.read(id(99), LAB));
    }

    @Test
    void aReaderFailureIsNeverReportedAsNoRoute() {
        var failure = new IllegalStateException("Reader unavailable");
        var route = new ProductionRoute((space, place) -> { throw failure; });
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> route.calculate(new Scenario(SPACE, A, ISLAND, false))));
    }

    @Test
    void neverFallsBackToUnavailableOrRestrictedEdges() {
        var unavailable = List.of(new Edge(id(30), A, D, 1, false, true, false, false, COMPATIBLE),
                new Edge(id(31), A, D, 1, true, false, false, false, COMPATIBLE),
                new Edge(id(32), A, D, 1, true, true, true, false, COMPATIBLE),
                new Edge(id(33), A, D, 1, true, true, false, true, COMPATIBLE),
                edge(34, D, A, 1, COMPATIBLE));
        assertEquals(NONE, new ProductionRoute(network(unavailable)).calculate(CASES.getFirst().request()));
    }

    @Test
    void tiesResolveByCanonicalVertexThenSegmentAndKeepFirstPredecessor() {
        var edges = List.of(edge(50, A, D, 10, UNKNOWN), edge(49, A, D, 10, UNKNOWN),
                edge(48, A, E, 10, UNKNOWN), edge(47, A, B, 5, UNKNOWN), edge(46, B, D, 5, UNKNOWN));
        for (var order : List.of(edges, edges.reversed())) {
            var solver = new ProductionRoute((space, place) -> new Snapshot(POINTS, Set.of(D, E), order));
            assertEquals(new Outcome(200, "ROUTE_FOUND", D, 10L, List.of(id(49))),
                    solver.calculate(CASES.getFirst().request()));
        }
    }

    @Test
    void rejectsMissingAccessAndOutOfRangeDistances() {
        var request = CASES.getFirst().request();
        assertEquals(INVALID, new ProductionRoute((s, p) -> new Snapshot(POINTS, Set.of(), EDGES))
                .calculate(request));
        for (long invalid : List.of(0L, -1L, 1_000_000_000_000L, Long.MAX_VALUE)) {
            var solver = new ProductionRoute(network(List.of(edge(41, A, D, invalid, UNKNOWN))));
            assertThrows(IllegalArgumentException.class, () -> solver.calculate(request));
        }
    }

    @Test
    void productionRouterIsIndependentOfBothAdapters() {
        var types = new ClassFileImporter().importClasses(
                ec.navispace.domain.navigation.service.PedestrianRouter.class,
                ec.navispace.domain.navigation.model.NavigationGraph.class);
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses()
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework..",
                        "java.sql..", "java.net..", "tools.jackson..", "org.postgresql..").check(types);
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses()
                .should().dependOnClassesThat().resideInAnyPackage("ec.navispace.cu02..",
                        "..infrastructure..", "..presentation..").check(types);
    }

    @Test
    void httpProbeReadsTheSameSevenCasesFromASyntheticServer() throws Exception {
        var json = JsonMapper.builder().build();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/public/spaces/" + SPACE + "/routes/calculate", exchange -> {
            try (exchange) {
                var input = json.readTree(exchange.getRequestBody());
                var request = new Scenario(SPACE, UUID.fromString(input.required("originPointId").asString()),
                        UUID.fromString(input.required("destinationPlaceId").asString()),
                        !input.required("mobilityCodes").isEmpty());
                Outcome expected = CASES.stream().filter(c -> c.request().equals(request))
                        .findFirst().orElseThrow().expected();
                var body = json.createObjectNode();
                if (expected.http() == 422) {
                    body.put("status", 422).put("code", "INVALID_ROUTE_SELECTION");
                } else {
                    body.put("estimated", true).put("status", expected.status())
                            .put("spaceId", SPACE.toString()).put("originPointId", request.origin().toString())
                            .put("destinationPlaceId", request.place().toString());
                    if (expected.access() == null) {
                        body.putNull("destinationAccessPointId").putNull("distanceMeters");
                    } else {
                        body.put("destinationAccessPointId", expected.access().toString())
                                .put("distanceMeters", expected.millimetres() / 1000.0);
                    }
                    var segments = body.putArray("segments");
                    for (UUID id : expected.segments()) {
                        var edge = EDGES.stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow();
                        segments.addObject().put("segmentId", id.toString()).put("fromPointId", edge.from().toString())
                                .put("toPointId", edge.to().toString()).put("distanceMeters", edge.millimetres()/1000.0);
                    }
                }
                var bytes = json.writeValueAsBytes(body);
                exchange.sendResponseHeaders(expected.http(), bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try (var client = HttpClient.newHttpClient()) {
            check(new HttpRouteProbe(client, URI.create("http://127.0.0.1:" + server.getAddress().getPort())));
        } finally {
            server.stop(0);
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "NAVI_CU02_COMPARE", matches = "1")
    void runSameScenariosAgainstBothDeployments() throws Exception {
        URI v2 = URI.create(System.getenv("NAVI_V2_URL"));
        URI v3 = URI.create(System.getenv("NAVI_V3_URL"));
        assertNotEquals(v2, v3);
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build()) {
            check(new ProductionRoute(network(EDGES)));
            assertAll(() -> check(new HttpRouteProbe(client, v2)), () -> check(new HttpRouteProbe(client, v3)));
        }
    }
}
