package ec.navispace.presentation.discovery;

import ec.navispace.application.discovery.PublicDiscovery;
import java.math.BigInteger;
import java.net.URI;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/v1/public/spaces/{spaceId}", produces = MediaType.APPLICATION_JSON_VALUE)
public class DiscoveryController {
    private static final Logger LOG = LoggerFactory.getLogger(DiscoveryController.class);
    private final PublicDiscovery discovery;

    public DiscoveryController(PublicDiscovery discovery) {
        this.discovery = discovery;
    }

    @GetMapping("/navigation-points")
    ResponseEntity<?> points(@PathVariable("spaceId") String space,
                             @RequestParam(value = "floorId", required = false) String floor,
                             @RequestParam(value = "page", required = false) String page,
                             @RequestParam(value = "size", required = false) String size) {
        return result(discovery.points(uuid(space), floor == null ? null : uuid(floor), page(page), size(size)));
    }

    @GetMapping("/navigation-points/{pointId}")
    ResponseEntity<?> point(@PathVariable("spaceId") String space, @PathVariable("pointId") String point) {
        return result(discovery.resolve(uuid(space), uuid(point)));
    }

    @GetMapping("/search")
    ResponseEntity<?> search(@PathVariable("spaceId") String space,
                             @RequestParam(value = "q", required = false) String query,
                             @RequestParam(value = "category", required = false) String category,
                             @RequestParam(value = "kind", required = false) String kind,
                             @RequestParam(value = "page", required = false) String page,
                             @RequestParam(value = "size", required = false) String size) {
        UUID id = uuid(space);
        BigInteger index = page(page);
        int limit = size(size);
        if (query == null && category == null) {
            return problem(HttpStatus.UNPROCESSABLE_CONTENT, "MISSING_CRITERIA",
                    "Faltan criterios de búsqueda", "Escribe un término de búsqueda o elige una categoría.");
        }
        return result(discovery.search(id, query, category, kind, index, limit));
    }

    private static UUID uuid(String value) {
        UUID id = UUID.fromString(value);
        if (!value.equalsIgnoreCase(id.toString())) throw new IllegalArgumentException();
        return id;
    }

    private static BigInteger page(String value) {
        return value == null ? BigInteger.ZERO : new BigInteger(value);
    }

    private static int size(String value) {
        return value == null ? 20 : Integer.parseInt(value);
    }

    private static ResponseEntity<?> result(Optional<?> value) {
        if (value.isEmpty()) {
            return problem(HttpStatus.NOT_FOUND, "NOT_FOUND",
                    "Recurso no encontrado", "Recurso público no disponible.");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value.get());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> invalid() {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER",
                "Parámetro no válido", "Parámetro inválido.");
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<ProblemDetail> catalogFailure(RuntimeException exception) {
        if (exception instanceof DataAccessResourceFailureException
                || exception instanceof BadSqlGrammarException sql && "42P01".equals(sql.getSQLException().getSQLState())) {
            return problem(HttpStatus.SERVICE_UNAVAILABLE, "CATALOG_UNAVAILABLE",
                    "Catálogo temporalmente no disponible", "Catálogo no disponible.");
        }
        LOG.error("Catalog query failed ({})", exception.getClass().getSimpleName());
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "CATALOG_ERROR",
                "Error al consultar el catálogo", "No se pudo consultar el catálogo.");
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create("urn:navispace:problem:" + code.toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setInstance(URI.create("urn:uuid:" + UUID.randomUUID()));
        problem.setProperty("code", code);
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }
}
