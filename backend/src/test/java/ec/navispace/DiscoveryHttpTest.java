package ec.navispace;

import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.Point;
import ec.navispace.application.discovery.PublicDiscovery.PointSummary;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import ec.navispace.presentation.discovery.DiscoveryController;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DiscoveryHttpTest {
    private final UUID space = UUID.randomUUID();
    private final UUID door = UUID.randomUUID();
    private final UUID lab = UUID.randomUUID();
    private final UUID service = UUID.randomUUID();
    private final UUID unavailable = UUID.randomUUID();
    private final UUID missingView = UUID.randomUUID();
    private final String base = "/api/v1/public/spaces/" + space;
    private final MockMvc http = MockMvcBuilders.standaloneSetup(new DiscoveryController(
            new PublicDiscovery(new PublicDiscovery.Reader() {
                public Optional<List<PointSummary>> selectablePoints(UUID id) {
                    if (!space.equals(id)) return Optional.empty();
                    return Optional.of(List.of(new PointSummary(door, null,
                            new Point("Point", List.of(-78.5, -0.2)), null, lab)));
                }

                public Optional<List<SearchItem>> publishedCatalog(UUID id) {
                    if (unavailable.equals(id)) throw new DataAccessResourceFailureException("private SQL");
                    if (missingView.equals(id)) {
                        throw new BadSqlGrammarException("read", "private SQL",
                                new SQLException("missing public_search_item", "42P01"));
                    }
                    if (!space.equals(id)) return Optional.empty();
                    return Optional.of(List.of(
                            new SearchItem(Kind.PLACE, lab, "Hidráulica", null,
                                    "Laboratorio", lab, null, false, null),
                            new SearchItem(Kind.SERVICE, service, "Consulta técnica", "SRV-01",
                                    "Asesoría", lab, null, false, null)));
                }
            }))).build();

    @Test
    void preservesRequiredNullsAndSeparatesIds() throws Exception {
        http.perform(get(base + "/navigation-points")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].placeId").value(lab.toString()))
                .andExpect(jsonPath("$.items[0].id").value(door.toString()))
                .andExpect(jsonPath("$.items[0].name").hasJsonPath())
                .andExpect(jsonPath("$.page.size").value(20));
        http.perform(get(base + "/navigation-points/" + door)).andExpect(status().isOk())
                .andExpect(jsonPath("$.location.type").value("Point"));
        http.perform(get(base + "/navigation-points/" + lab)).andExpect(status().isNotFound());
        http.perform(get(base + "/navigation-points").param("floorId", UUID.randomUUID().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.page.totalElements").value(0));
    }

    @Test
    void searchableIsIndependentFromNavigable() throws Exception {
        http.perform(get(base + "/search").param("q", "HIDRAULICA").param("kind", "PLACE"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.items[0].navigable").value(false))
                .andExpect(jsonPath("$.items[0].location").hasJsonPath())
                .andExpect(jsonPath("$.promotions").isEmpty());
        http.perform(get(base + "/search").param("category", "laboratorio").param("page", "99"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void emptySearchIsDifferentFromAnUnknownSpace() throws Exception {
        http.perform(get(base + "/search").param("q", "sin coincidencias"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.page.totalElements").value(0))
                .andExpect(jsonPath("$.promotions").isEmpty());
        String missing = "/api/v1/public/spaces/" + UUID.randomUUID();
        for (String suffix : List.of("/search?q=Hidraulica", "/navigation-points", "/navigation-points/" + door)) {
            http.perform(get(missing + suffix)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }
    }

    @Test
    void searchAndAccessUseTheSamePlaceWithoutExposingTheDoorAsDestination() throws Exception {
        http.perform(get(base + "/search").param("q", "HIDRÁULICA").param("kind", "PLACE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].placeId").value(lab.toString()))
                .andExpect(jsonPath("$.items[0].name").value("Hidráulica"));
        http.perform(get(base + "/navigation-points/" + door))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(door.toString()))
                .andExpect(jsonPath("$.placeId").value(lab.toString()));
    }

    @Test
    void serviceKeepsItsOwnCategoryAndUsesTheLinkedPlaceForRouting() throws Exception {
        http.perform(get(base + "/search").param("kind", "SERVICE")
                        .param("category", "ASESORIA").param("q", "srv-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].kind").value("SERVICE"))
                .andExpect(jsonPath("$.items[0].id").value(service.toString()))
                .andExpect(jsonPath("$.items[0].placeId").value(lab.toString()))
                .andExpect(jsonPath("$.items[0].category").value("Asesoría"))
                .andExpect(jsonPath("$.items[0].navigable").value(false));
        http.perform(get(base + "/search").param("kind", "SERVICE").param("category", "Laboratorio"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.page.totalElements").value(0));
    }

    @Test
    void missingProjectionCannotMasqueradeAsAnEmptyPublicCatalog() throws Exception {
        http.perform(get("/api/v1/public/spaces/" + missingView + "/search?q=Hidraulica&kind=PLACE"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("CATALOG_UNAVAILABLE"))
                .andExpect(jsonPath("$.detail").value("Catálogo no disponible."))
                .andExpect(jsonPath("$.items").doesNotExist());
    }

    @Test
    void rejectsBadInputAndSanitizesFailures() throws Exception {
        for (String path : List.of("/search?q=x&size=0", "/search?kind=UNKNOWN&q=a", "/search?q=",
                "/navigation-points?floorId=1-1-1-1-1", "/navigation-points?page=-1")) {
            http.perform(get(base + path)).andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
        }
        http.perform(get(base + "/search")).andExpect(status().is(422));
        http.perform(get("/api/v1/public/spaces/" + unavailable + "/search?q=a"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Catálogo no disponible."));
    }
}
