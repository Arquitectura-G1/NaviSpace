package ec.navispace;

import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.application.discovery.PublicDiscovery.*;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PublicDiscoveryTest {
    private static final BigInteger ZERO = BigInteger.ZERO;
    private static final UUID SPACE = UUID.randomUUID();
    private static final UUID LAB = UUID.randomUUID();
    private static final UUID FLOOR = UUID.randomUUID();
    private static final Point LOCATION = new Point("Point", List.of(-78.5, -0.2));
    private static final PointSummary ENTRY = new PointSummary(UUID.randomUUID(), "Entrada de la facultad", LOCATION, null, null);
    private static final PointSummary DOOR = new PointSummary(UUID.randomUUID(), "Acceso al laboratorio", LOCATION, FLOOR, LAB);

    private static SearchItem item(String name, String code, String category, Kind kind, UUID place, boolean navigable) {
        UUID id = kind == Kind.PLACE ? place : UUID.randomUUID();
        return new SearchItem(kind, id, name, code, category, place, null, navigable, null);
    }

    private static final SearchItem EXACT = item("Hidráulica", "A", "LABORATORIO", Kind.PLACE, UUID.randomUUID(), false);
    private static final SearchItem PREFIX = item("Hidráulica avanzada", "B", "LABORATORIO", Kind.PLACE, UUID.randomUUID(), true);
    private static final SearchItem SUBSTRING = item("Laboratorio de Hidráulica", "lab-hidraulica", "LABORATORIO", Kind.PLACE, LAB, true);
    private static final SearchItem SERVICE = item("Hidráulica servicio", "C", "SERVICIO", Kind.SERVICE, LAB, true);
    private static final PublicDiscovery DISCOVERY = new PublicDiscovery(new PublicDiscovery.Reader() {
        public Optional<List<PointSummary>> selectablePoints(UUID id) {
            return SPACE.equals(id) ? Optional.of(List.of(ENTRY, DOOR)) : Optional.empty();
        }
        public Optional<List<SearchItem>> publishedCatalog(UUID id) {
            return SPACE.equals(id) ? Optional.of(List.of(SUBSTRING, SERVICE, PREFIX, EXACT)) : Optional.empty();
        }
    });

    @Test void accentInsensitiveRankingPreservesName() {
        for (String q : List.of("Hidraulica", "HIDRÁULICA")) {
            var page = DISCOVERY.search(SPACE, q, null, "PLACE", ZERO, 20).orElseThrow();
            assertEquals(List.of(EXACT, PREFIX, SUBSTRING), page.items());
            assertEquals("Laboratorio de Hidráulica", page.items().getLast().name());
            assertFalse(page.items().getFirst().navigable());
            assertTrue(page.promotions().isEmpty());
        }
    }
    @Test void codeAndCategoryAndKindFilter() {
        assertEquals(List.of(SUBSTRING), DISCOVERY.search(SPACE, "lab-hidraulica", null, null, ZERO, 20).orElseThrow().items());
        assertEquals(List.of(SERVICE), DISCOVERY.search(SPACE, null, "servicio", "SERVICE", ZERO, 20).orElseThrow().items());
        assertEquals(List.of(), DISCOVERY.search(SPACE, "inexistente", null, null, ZERO, 20).orElseThrow().items());
    }
    @Test void pageBoundariesDoNotRepeatItems() {
        var a = DISCOVERY.search(SPACE, "hidraulica", null, "PLACE", ZERO, 2).orElseThrow();
        var b = DISCOVERY.search(SPACE, "hidraulica", null, "PLACE", BigInteger.ONE, 2).orElseThrow();
        assertEquals(List.of(EXACT, PREFIX), a.items());
        assertEquals(List.of(SUBSTRING), b.items());
        assertEquals(3, a.page().totalElements());
        assertEquals(2, b.page().totalPages());
        assertTrue(DISCOVERY.search(SPACE, "hidraulica", null, "PLACE", BigInteger.TEN.pow(50), 2).orElseThrow().items().isEmpty());
    }
    @Test void validatesInputAndScope() {
        assertThrows(IllegalArgumentException.class, () -> DISCOVERY.search(SPACE, null, null, null, ZERO, 20));
        assertThrows(IllegalArgumentException.class, () -> DISCOVERY.search(SPACE, " ", null, null, ZERO, 20));
        assertThrows(IllegalArgumentException.class, () -> DISCOVERY.search(SPACE, "lab", null, "INVALID", ZERO, 20));
        assertThrows(IllegalArgumentException.class, () -> DISCOVERY.points(SPACE, null, ZERO, 101));
        assertThrows(IllegalArgumentException.class, () -> DISCOVERY.points(SPACE, null, BigInteger.ONE.negate(), 20));
        assertTrue(DISCOVERY.search(UUID.randomUUID(), "lab", null, null, ZERO, 20).isEmpty());
        assertTrue(DISCOVERY.points(UUID.randomUUID(), null, ZERO, 20).isEmpty());
    }
    @Test void pointSelectionKeepsDoorAndPlaceDistinct() {
        assertEquals(List.of(DOOR, ENTRY), DISCOVERY.points(SPACE, null, ZERO, 20).orElseThrow().items());
        assertEquals(List.of(DOOR), DISCOVERY.points(SPACE, FLOOR, ZERO, 20).orElseThrow().items());
        assertEquals(DOOR.placeId(), SUBSTRING.placeId());
        assertNotEquals(DOOR.id(), SUBSTRING.placeId());
    }

    @Test void aServiceAndItsPlaceRemainSeparateWhenPaginating() {
        var first = DISCOVERY.search(SPACE, "hidraulica", null, null, ZERO, 3).orElseThrow();
        var second = DISCOVERY.search(SPACE, "hidraulica", null, null, BigInteger.ONE, 3).orElseThrow();
        assertEquals(List.of(EXACT, PREFIX, SERVICE), first.items());
        assertEquals(List.of(SUBSTRING), second.items());
        assertEquals(4, second.page().totalElements());
        assertEquals(SUBSTRING.id(), SERVICE.placeId());
        assertNotEquals(SERVICE.id(), SERVICE.placeId());
    }
}
