package com.hrms.common.tenant;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;

/**
 * Finds the tenant of an HTTP request. Sprint 2's common-security adds a JWT-claim resolver that
 * takes precedence and rejects requests whose header and token disagree.
 */
@FunctionalInterface
public interface TenantResolver {

    /**
     * @return the tenant, empty if the request carries none
     * @throws InvalidTenantException if a tenant is present but malformed
     */
    Optional<UUID> resolve(HttpServletRequest request);
}
