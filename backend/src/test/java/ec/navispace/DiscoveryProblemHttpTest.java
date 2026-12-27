package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;

import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.PointSummary;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.BadSqlGrammarException;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(DiscoveryProblemHttpTest.Fixtures.class)
class DiscoveryProblemHttpTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final UUID SPACE = UUID.randomUUID();
    private static final UUID MISSING_VIEW = UUID.randomUUID();
    private static final UUID BROKEN_DATA = UUID.randomUUID();
    @LocalServerPort private int port;

    @Test
    void invalidParameter() throws Exception {
        check(SPACE + "/navigation-points?size=101", 400, "INVALID_PARAMETER", "invalid-parameter",
                "Parámetro no válido", "Parámetro inválido.");
    }

    @Test
    void unknownPointHasNoIdentifyingInformation() throws Exception {
        check(SPACE + "/navigation-points/" + UUID.randomUUID(), 404, "NOT_FOUND", "not-found",
                "Recurso no encontrado", "Recurso público no disponible.");
    }

    @Test
    void missingSearchCriteria() throws Exception {
        check(SPACE + "/search", 422, "MISSING_CRITERIA", "missing-criteria",
                "Faltan criterios de búsqueda", "Escribe un término de búsqueda o elige una categoría.");
    }

    @Test
    void internalFailuresDoNotExposeTechnicalDetails() throws Exception {
        for (String path : List.of("/search?q=privado", "/navigation-points")) {
            check(BROKEN_DATA + path, 500, "CATALOG_ERROR", "catalog-error",
                    "Error al consultar el catálogo", "No se pudo consultar el catálogo.");
        }
    }

    @Test
    void missingViewHasAnOpaqueInstance() throws Exception {
        check(MISSING_VIEW + "/search?q=privado", 503, "CATALOG_UNAVAILABLE", "catalog-unavailable",
                "Catálogo temporalmente no disponible", "Catálogo no disponible.");
    }

    private void check(String path, int status, String code, String slug, String title, String detail) throws Exception {
        var uri = URI.create("http://127.0.0.1:" + port + "/api/v1/public/spaces/" + path);
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json, application/problem+json").GET().build();
        try (var client = HttpClient.newHttpClient()) {
            String previous = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                var response = client.send(request, HttpResponse.BodyHandlers.ofString());
                assertThat(response.statusCode()).isEqualTo(status);
                assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
                assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
                var body = JSON.readTree(response.body());
                assertThat(body.propertyNames()).containsExactlyInAnyOrder(
                        "type", "title", "status", "detail", "instance", "code");
                assertThat(body.required("type").stringValue()).isEqualTo("urn:navispace:problem:" + slug);
                assertThat(body.required("title").stringValue()).isEqualTo(title);
                assertThat(body.required("status").isInt()).isTrue();
                assertThat(body.required("status").intValue()).isEqualTo(status);
                assertThat(body.required("code").stringValue()).isEqualTo(code);
                assertThat(body.required("detail").stringValue()).isEqualTo(detail);
                var instance = body.required("instance").stringValue();
                assertThat(instance).startsWith("urn:uuid:").isNotEqualTo(previous);
                UUID occurrence = UUID.fromString(instance.substring("urn:uuid:".length()));
                assertThat(instance).isEqualTo("urn:uuid:" + occurrence);
                assertThat(path).doesNotContain(occurrence.toString());
                previous = instance;
            }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Fixtures {
        @Bean
        @Primary
        PublicDiscovery discoveryWithFailures() {
            return new PublicDiscovery(new PublicDiscovery.Reader() {
                @Override
                public Optional<List<PointSummary>> selectablePoints(UUID spaceId) {
                    if (BROKEN_DATA.equals(spaceId)) throw new IllegalStateException("private details");
                    return Optional.empty();
                }

                @Override
                public Optional<List<SearchItem>> publishedCatalog(UUID spaceId) {
                    if (MISSING_VIEW.equals(spaceId)) {
                        throw new BadSqlGrammarException("read", "private SQL",
                                new SQLException("missing public_search_item", "42P01"));
                    }
                    throw new DataIntegrityViolationException("private SQL");
                }
            });
        }
    }
}
