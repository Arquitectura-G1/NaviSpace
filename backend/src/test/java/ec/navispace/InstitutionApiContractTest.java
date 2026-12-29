package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.navispace.modules.institution.api.AuthorizationScope;
import ec.navispace.modules.institution.api.PublishedServiceListings.PublishedServiceListing;
import ec.navispace.modules.institution.api.PublishedServiceListings.Promotion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InstitutionApiContractTest {
    private static PublishedServiceListing listing(List<Promotion> promotions) {
        return new PublishedServiceListing(UUID.randomUUID(), "Copias", null, "SERVICIO", null,
                UUID.randomUUID(), "Papeleria", UUID.randomUUID(), "Bloque A",
                null, null, false, null, null, promotions);
    }

    @Test
    void unknownDataStaysUnknown() {
        var listing = listing(List.of());
        assertThat(listing.price()).isNull();
        assertThat(listing.openingPeriods()).isNull();
        assertThat(listing.code()).isNull();
        assertThat(listing.description()).isNull();
        assertThat(listing.floorId()).isNull();
        assertThat(listing.location()).isNull();
    }

    @Test
    void promotionsAreCopiedAndNeverNull() {
        var promotions = new ArrayList<>(List.of(new Promotion(UUID.randomUUID(), "2x1", null)));
        var listing = listing(promotions);
        promotions.clear();
        assertThat(listing.promotions()).hasSize(1);
        assertThatThrownBy(() -> listing(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void requiredFieldsAreEnforced() {
        assertThatThrownBy(() -> new PublishedServiceListing(null, "Copias", null, "SERVICIO", null,
                UUID.randomUUID(), "Papeleria", UUID.randomUUID(), "Bloque A",
                null, null, false, null, null, List.of())).isInstanceOf(NullPointerException.class);
    }

    @Test
    void scopeCopiesItsOperationsAndAllowsOnlyListedCodes() {
        Set<String> operations = new HashSet<>(Set.of("EDIT_SERVICES"));
        var scope = new AuthorizationScope(UUID.randomUUID(), operations);
        operations.add("DELETE_SPACES");
        assertThat(scope.allowedOperations()).containsExactly("EDIT_SERVICES");
        assertThat(scope.allows("EDIT_SERVICES")).isTrue();
        assertThat(scope.allows("DELETE_SPACES")).isFalse();
    }

    @Test
    void scopeRejectsNullOrganizationAndBlankCodes() {
        assertThatThrownBy(() -> new AuthorizationScope(null, Set.of("EDIT_SERVICES")))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AuthorizationScope(UUID.randomUUID(), Set.of(" ")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
