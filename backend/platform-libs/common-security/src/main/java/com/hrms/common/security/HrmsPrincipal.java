package com.hrms.common.security;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The authenticated caller, built from a validated access token.
 *
 * <p>Token claims (issued by identity-service): {@code sub} user id (UUID), {@code user_type}
 * (TENANT|PLATFORM), {@code tenant_id} (TENANT users), {@code employee_id} (optional), {@code name},
 * {@code roles}, {@code perms} (permission codes, see docs/architecture/permission-catalog.md).
 */
public record HrmsPrincipal(
        UUID userId,
        UserType type,
        UUID tenantId,
        UUID employeeId,
        String name,
        Set<String> roles,
        Set<String> permissions) {

    public HrmsPrincipal {
        roles = Set.copyOf(roles);
        permissions = Set.copyOf(permissions);
    }

    /** Prefix of permissions that are never tenant-assignable (permission catalog). */
    public static final String PLATFORM_PERMISSION_PREFIX = "platform.";

    /**
     * Whether the token grants {@code permission}. {@code platform.*} permissions only count for
     * platform users, so a tenant token can never reach platform APIs, even if mis-issued.
     */
    public boolean hasPermission(String permission) {
        if (permission.startsWith(PLATFORM_PERMISSION_PREFIX) && !isPlatformUser()) {
            return false;
        }
        return permissions.contains(permission);
    }

    public Optional<UUID> tenant() {
        return Optional.ofNullable(tenantId);
    }

    public boolean isPlatformUser() {
        return type == UserType.PLATFORM;
    }
}
