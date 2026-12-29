package ec.navispace.modules.institution.api;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * R04: the organization an administrator is authorized for, plus the administrative operations
 * allowed ("Ambito de autorizacion").
 *
 * <p>RN-F04-01: an administrator may only modify information of the organization they are
 * authorized for. There is no per-space scope in the DDD. The operation codes are opaque; their
 * vocabulary belongs to BC04. The rule identifiers come from the team's description; their
 * wording is pending verification against the DDD.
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

    public boolean allows(String operationCode) {
        return allowedOperations.contains(operationCode);
    }
}
