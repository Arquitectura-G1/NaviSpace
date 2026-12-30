package ec.navispace.modules.navigation.presentation;

import ec.navispace.modules.navigation.api.NavigationQueries;
import ec.navispace.modules.navigation.api.RouteResult;
import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RestController
public class RouteController {
    private static final Logger LOG = LoggerFactory.getLogger(RouteController.class);
    private static final Set<String> REQUEST_FIELDS = Set.of("originPointId", "destinationPlaceId", "mobilityCodes");
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .build();

    private final NavigationQueries calculation;

    public RouteController(NavigationQueries calculation) {
        this.calculation = calculation;
    }

    @PostMapping(path = "/api/v1/public/spaces/{spaceId}/routes/calculate", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<RouteResult> calculate(@PathVariable String spaceId,
                                          @RequestHeader(value = HttpHeaders.CONTENT_TYPE, required = false) String contentType,
                                          @RequestBody(required = false) byte[] body) {
        UUID space = uuid(spaceId);
        if (body == null || body.length == 0) {
            throw new InvalidRequest();
        }
        checkContentType(contentType);
        RouteRequest request = parse(body);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(calculation.calculate(space, request.originPointId(), request.destinationPlaceId(), request.stepFree()));
    }

    private static void checkContentType(String contentType) {
        try {
            if (contentType != null && MediaType.APPLICATION_JSON.equalsTypeAndSubtype(MediaType.parseMediaType(contentType))) {
                return;
            }
        } catch (IllegalArgumentException invalid) {
            throw new UnsupportedFormat();
        }
        throw new UnsupportedFormat();
    }

    private static RouteRequest parse(byte[] body) {
        JsonNode json;
        try {
            json = JSON.readTree(body);
        } catch (JacksonException malformed) {
            throw new InvalidRequest();
        }
        if (json == null || !json.isObject() || !REQUEST_FIELDS.equals(Set.copyOf(json.propertyNames()))) {
            throw new InvalidRequest();
        }
        UUID origin = uuid(json.path("originPointId").stringValue(null));
        UUID destination = uuid(json.path("destinationPlaceId").stringValue(null));
        JsonNode mobility = json.path("mobilityCodes");
        if (!mobility.isArray()) {
            throw new InvalidRequest();
        }
        for (JsonNode code : mobility) {
            if (!code.isString()) {
                throw new InvalidRequest();
            }
        }
        if (mobility.size() > 1 || (!mobility.isEmpty() && !"STEP_FREE".equals(mobility.get(0).stringValue()))) {
            throw new UnsupportedMobility();
        }
        return new RouteRequest(origin, destination, !mobility.isEmpty());
    }

    private static UUID uuid(String value) {
        if (value != null && value.length() == 36) {
            try {
                UUID id = UUID.fromString(value);
                if (id.toString().equalsIgnoreCase(value)) {
                    return id;
                }
            } catch (IllegalArgumentException malformed) {
                throw new InvalidRequest();
            }
        }
        throw new InvalidRequest();
    }

    @ExceptionHandler({InvalidRequest.class, HttpMessageNotReadableException.class})
    ResponseEntity<ProblemDetail> invalidRequest() {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_ROUTE_REQUEST",
                "Solicitud de ruta no válida", "Revisa los datos de la solicitud de ruta.");
    }

    @ExceptionHandler({UnsupportedFormat.class, HttpMediaTypeNotSupportedException.class})
    ResponseEntity<ProblemDetail> unsupportedFormat() {
        return problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "Formato no admitido", "Envía la solicitud de ruta en formato application/json.");
    }

    @ExceptionHandler(UnsupportedMobility.class)
    ResponseEntity<ProblemDetail> unsupportedMobility() {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "UNSUPPORTED_MOBILITY_CRITERIA",
                "Criterios de movilidad no admitidos", "Los criterios de movilidad seleccionados no están disponibles.");
    }

    @ExceptionHandler(NavigationQueries.Failure.class)
    ResponseEntity<ProblemDetail> calculationFailed(NavigationQueries.Failure failure) {
        return switch (failure.kind()) {
            case SPACE_NOT_FOUND -> problem(HttpStatus.NOT_FOUND, "SPACE_NOT_FOUND",
                    "Espacio no encontrado", "No se encontró el espacio solicitado.");
            case INVALID_SELECTION -> problem(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_ROUTE_SELECTION",
                    "Origen o destino no válido", "Selecciona un origen y un destino válidos para este espacio.");
            case UNAVAILABLE -> problem(HttpStatus.SERVICE_UNAVAILABLE, "ROUTING_UNAVAILABLE",
                    "Cálculo de rutas no disponible", "El cálculo de rutas no está disponible por el momento. Inténtalo más tarde.");
        };
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<ProblemDetail> unexpectedFailure(RuntimeException failure) {
        LOG.error("Route calculation failed ({})", failure.getClass().getSimpleName());
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "ROUTING_ERROR",
                "Error al calcular la ruta", "No se pudo calcular la ruta. Vuelve a intentarlo.");
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String title, String detail) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setTitle(title);
        body.setType(URI.create("urn:navispace:problem:" + code.toLowerCase(Locale.ROOT).replace('_', '-')));
        body.setInstance(URI.create("urn:uuid:" + UUID.randomUUID()));
        body.setProperty("code", code);
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
    }

    private record RouteRequest(UUID originPointId, UUID destinationPlaceId, boolean stepFree) {}

    private static final class InvalidRequest extends RuntimeException {}

    private static final class UnsupportedFormat extends RuntimeException {}

    private static final class UnsupportedMobility extends RuntimeException {}
}
