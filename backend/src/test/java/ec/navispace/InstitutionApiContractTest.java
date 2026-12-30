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
        var organization = UUID.randomUUID();
        var scope = new AuthorizationScope(organization, operations);
        operations.add("DELETE_SPACES");
        assertThat(scope.allowedOperations()).containsExactly("EDIT_SERVICES");
        assertThat(scope.allows(organization, "EDIT_SERVICES")).isTrue();
        assertThat(scope.allows(organization, "DELETE_SPACES")).isFalse();
    }

    /** RN-F04-01: an administrator can only modify the organization they are authorized for. */
    @Test
    void administratorOfOneOrganizationCannotModifyAnother() {
        var own = UUID.randomUUID();
        var other = UUID.randomUUID();
        var scope = new AuthorizationScope(own, Set.of("EDIT_SERVICES", "EDIT_PROMOTIONS"));
        assertThat(scope.allows(own, "EDIT_SERVICES")).isTrue();
        assertThat(scope.allows(other, "EDIT_SERVICES")).isFalse();
        assertThat(scope.allows(other, "EDIT_PROMOTIONS")).isFalse();
    }

    @Test
    void unknownTargetOrganizationIsDenied() {
        var scope = new AuthorizationScope(UUID.randomUUID(), Set.of("EDIT_SERVICES"));
        assertThat(scope.allows(null, "EDIT_SERVICES")).isFalse();
    }

    @Test
    void emptyOperationsDenyEvenTheOwnOrganization() {
        var own = UUID.randomUUID();
        assertThat(new AuthorizationScope(own, Set.of()).allows(own, "EDIT_SERVICES")).isFalse();
    }

    @Test
    void scopeRejectsNullOrganizationAndBlankCodes() {
        assertThatThrownBy(() -> new AuthorizationScope(null, Set.of("EDIT_SERVICES")))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AuthorizationScope(UUID.randomUUID(), Set.of(" ")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
