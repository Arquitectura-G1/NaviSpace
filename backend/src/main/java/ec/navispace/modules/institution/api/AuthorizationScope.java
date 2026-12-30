package ec.navispace.modules.institution.api;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * R04: the organization an administrator is authorized for, plus the administrative operations
 * allowed ("Ambito de autorizacion").
 *
 * <p>RN-F04-01: "Toda operacion administrativa requerira autenticacion y autorizacion. El
 * administrador unicamente podra modificar informacion de la organizacion para la que esta
 * autorizado." Both parts are checked together by {@link #allows(UUID, String)}: the target
 * organization must be the authorized one and the operation must be allowed. There is no
 * per-space scope in the DDD. The operation codes are opaque; their vocabulary belongs to BC04.
 * R04 is consumed by BC02 (checked against the DDD, version 12).
 */
public record AuthorizationScope(UUID organizationId, Set<String> allowedOperations) {
    public AuthorizationScope {
        Objects.requireNonNull(organizationId);
        allowedOperations = Set.copyOf(allowedOperations);
        for (String code : allowedOperations) {
            if (code.isBlank()) {
                throw new IllegalArgumentException("An operation code cannot be blank.");
            }
        }
    }

    /**
     * Whether the administrator may run the operation on the data of the target organization.
     * It denies by default: an unknown (null) target organization or another organization is
     * never allowed, whatever the operation.
     */
    public boolean allows(UUID targetOrganizationId, String operationCode) {
        return organizationId.equals(targetOrganizationId) && allowedOperations.contains(operationCode);
    }
}
