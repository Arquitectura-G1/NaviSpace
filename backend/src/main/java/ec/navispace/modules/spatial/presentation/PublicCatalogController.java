package ec.navispace.modules.spatial.presentation;

import com.fasterxml.jackson.annotation.JsonRawValue;
import ec.navispace.modules.spatial.application.PublicCatalog;
import ec.navispace.modules.spatial.application.PublicCatalog.FeatureProperties;
import ec.navispace.modules.spatial.application.PublicCatalog.MapFeature;
import ec.navispace.modules.spatial.application.PublicCatalog.SpacePage;
import java.math.BigInteger;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/spaces")
public class PublicCatalogController {
    private static final MediaType GEO_JSON = MediaType.parseMediaType("application/geo+json");
    private final PublicCatalog catalog;

    public PublicCatalogController(PublicCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping(produces = "application/json")
    SpacePage spaces(@RequestParam(name = "page", required = false) String page,
                     @RequestParam(name = "size", required = false) String size) {
        BigInteger index;
        int pageSize;
        try {
            index = page == null ? BigInteger.ZERO : new BigInteger(page);
            pageSize = size == null ? 20 : Integer.parseInt(size);
        } catch (NumberFormatException ignored) {
            throw new IllegalArgumentException("page y size deben ser enteros válidos.");
        }
        return catalog.spaces(index, pageSize);
    }

    @GetMapping(value = "/{spaceId}/map", produces = "application/geo+json")
    ResponseEntity<?> map(@PathVariable("spaceId") String spaceId,
                          @RequestParam(name = "floorId", required = false) String floorId) {
        return catalog.map(uuid(spaceId, "spaceId"), floorId == null ? null : uuid(floorId, "floorId"))
                .<ResponseEntity<?>>map(features -> ResponseEntity.ok().contentType(GEO_JSON)
                        .body(new FeatureCollection("FeatureCollection", features.stream().map(Feature::new).toList())))
                .orElseGet(() -> problem(HttpStatus.NOT_FOUND, "SPACE_NOT_FOUND", "El espacio público no existe."));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> invalidRequest(IllegalArgumentException failure) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER", failure.getMessage());
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ProblemDetail> databaseFailure(DataAccessException failure) {
        if (failure instanceof DataAccessResourceFailureException) {
            return problem(HttpStatus.SERVICE_UNAVAILABLE, "CATALOG_UNAVAILABLE", "El catálogo no está disponible.");
        }
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "CATALOG_ERROR", "No se pudo consultar el catálogo.");
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String detail) {
        ProblemDetail response = ProblemDetail.forStatusAndDetail(status, detail);
        response.setType(URI.create("about:blank"));
        response.setProperty("code", code);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(response);
    }

    private static UUID uuid(String value, String name) {
        try {
            UUID id = UUID.fromString(value);
            if (id.toString().equalsIgnoreCase(value)) {
                return id;
            }
        } catch (IllegalArgumentException ignored) {
            // Provide the same problem for every non-canonical UUID.
        }
        throw new IllegalArgumentException(name + " debe ser un UUID válido.");
    }

    record FeatureCollection(String type, List<Feature> features) {}

    record Feature(String type, UUID id, @JsonRawValue String geometry, FeatureProperties properties) {
        Feature(MapFeature feature) {
            this("Feature", feature.id(), feature.geometry(), feature.properties());
        }
    }
}
