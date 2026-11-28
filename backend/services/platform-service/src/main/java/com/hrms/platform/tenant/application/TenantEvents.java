package com.hrms.platform.tenant.application;

import java.util.UUID;

/**
 * Event payloads published to the outbox (ADR 0003). Consumers: identity-service (create the tenant's
 * roles and invite the admin), later notification and billing.
 */
public final class TenantEvents {

    public static final String TENANT_CREATED = "platform.tenant.created.v1";
    public static final String TENANT_STATUS_CHANGED = "platform.tenant.status-changed.v1";

    private TenantEvents() {}

    public record TenantCreated(
            UUID tenantId,
            String code,
            String name,
            String status,
            String planCode,
            String primaryAdminEmail,
            String primaryAdminName) {}

    public record TenantStatusChanged(UUID tenantId, String code, String fromStatus, String toStatus, String reason) {}
}
