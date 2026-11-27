package com.hrms.common.tenant;

import java.util.UUID;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;

/**
 * Tells Hibernate which tenant a session belongs to. Without a tenant it returns the all-zero UUID,
 * which matches no real rows: reads return nothing, and inserts are refused by
 * {@link TenantEntity#requireTenantOnInsert()}. Sessions without tenant entities are unaffected.
 */
public class HibernateTenantResolver implements CurrentTenantIdentifierResolver<UUID> {

    /** Never assigned to a real tenant. */
    public static final UUID NO_TENANT = new UUID(0L, 0L);

    @Override
    public UUID resolveCurrentTenantIdentifier() {
        return TenantContext.current().orElse(NO_TENANT);
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return false;
    }
}
