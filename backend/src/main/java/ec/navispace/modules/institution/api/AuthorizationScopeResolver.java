package ec.navispace.modules.institution.api;

import java.util.Optional;
import java.util.UUID;

/**
 * R04, BC04 to BC02: resolves the {@link AuthorizationScope} of an administrator.
 *
 * <p>The administrator identifier as a UUID is an assumption pending confirmation of what
 * identifies the authenticated administrator.
 */
public interface AuthorizationScopeResolver {
    /**
     * Empty if the administrator is unknown or has no institutional authorization. Visitors are
     * public and never have a scope.
     */
    Optional<AuthorizationScope> resolve(UUID administratorId);
}
