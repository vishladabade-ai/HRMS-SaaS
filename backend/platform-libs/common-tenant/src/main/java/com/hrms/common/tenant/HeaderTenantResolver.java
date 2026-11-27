package com.hrms.common.tenant;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;

/** Reads the tenant from the header the gateway sets (default {@code X-Tenant-Id}). */
public class HeaderTenantResolver implements TenantResolver {

    private final String headerName;

    public HeaderTenantResolver(String headerName) {
        this.headerName = headerName;
    }

    @Override
    public Optional<UUID> resolve(HttpServletRequest request) {
        String raw = request.getHeader(headerName);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            UUID tenant = UUID.fromString(raw.trim());
            if (tenant.equals(HibernateTenantResolver.NO_TENANT)) {
                throw new InvalidTenantException();
            }
            return Optional.of(tenant);
        } catch (IllegalArgumentException e) {
            throw new InvalidTenantException();
        }
    }
}
