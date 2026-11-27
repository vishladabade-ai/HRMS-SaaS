package com.hrms.common.tenant;

import java.util.UUID;

/**
 * Marks an entity whose table holds tenant data. The SQL tenant guard protects the tables of every
 * {@code TenantScoped} entity. Implemented by {@link TenantEntity} and common-audit's
 * {@code TenantAuditedEntity}.
 */
public interface TenantScoped {

    UUID getTenantId();
}
