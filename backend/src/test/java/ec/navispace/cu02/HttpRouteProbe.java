package ec.navispace.cu02;

import ec.navispace.cu02.Scenario.Outcome;
import ec.navispace.cu02.Scenario.RouteProbe;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

record HttpRouteProbe(HttpClient client, URI base) implements RouteProbe {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Override
    public Outcome calculate(Scenario request) throws Exception {
        URI url = base.resolve("/api/v1/public/spaces/" + request.space() + "/routes/calculate");
        String input = JSON.writeValueAsString(Map.of("originPointId", request.origin(),
                "destinationPlaceId", request.place(),
                "mobilityCodes", request.stepFree() ? List.of("STEP_FREE") : List.of()));
        var response = client.send(HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(input))
                .build(), HttpResponse.BodyHandlers.ofString());
        var body = JSON.readTree(response.body());
        if (response.statusCode() == 422) {
            assertEquals(422, body.required("status").asInt());
            assertEquals("INVALID_ROUTE_SELECTION", body.required("code").asString());
            return new Outcome(422, "INVALID_ROUTE_SELECTION", null, null, List.of());
        }
        assertEquals(200, response.statusCode());
        assertEquals(request.space().toString(), body.required("spaceId").asString());
        assertEquals(request.origin().toString(), body.required("originPointId").asString());
        assertEquals(request.place().toString(), body.required("destinationPlaceId").asString());
        assertTrue(body.required("estimated").asBoolean());
        var access = body.required("destinationAccessPointId");
        var distance = body.required("distanceMeters");
        var segments = new ArrayList<UUID>();
        assertTrue(body.required("segments").isArray());
        UUID current = request.origin();
        long total = 0;
        for (var segment : body.path("segments")) {
            assertEquals(current.toString(), segment.required("fromPointId").asString());
            current = UUID.fromString(segment.required("toPointId").asString());
            segments.add(UUID.fromString(segment.required("segmentId").asString()));
            long mm = segment.required("distanceMeters").decimalValue().movePointRight(3).longValueExact();
            assertTrue(mm > 0);
            total = Math.addExact(total, mm);
        }
        if (!access.isNull()) assertEquals(current.toString(), access.asString());
        Long mm = distance.isNull() ? null : distance.decimalValue().movePointRight(3).longValueExact();
        if (mm != null) assertEquals(total, mm.longValue());
        return new Outcome(200, body.required("status").asString(),
                access.isNull() ? null : UUID.fromString(access.asString()), mm, segments);
    }
}
