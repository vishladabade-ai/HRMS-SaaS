package com.hrms.identity.authserver.infrastructure;

import com.hrms.common.events.EventEnvelope;
import com.hrms.common.events.EventHandler;
import com.hrms.identity.account.application.TenantProvisioningService;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Consumes platform-service tenant events pushed to /internal/events (ADR 0003). */
@Component
public class PlatformTenantEventsHandler implements EventHandler {

    static final String TENANT_CREATED = "platform.tenant.created.v1";
    static final String TENANT_STATUS_CHANGED = "platform.tenant.status-changed.v1";

    private final TenantProvisioningService provisioning;

    public PlatformTenantEventsHandler(TenantProvisioningService provisioning) {
        this.provisioning = provisioning;
    }

    /** Payload of platform.tenant.created.v1 (fields identity-service needs; others are ignored). */
    record TenantCreated(
            UUID tenantId, String code, String status, String primaryAdminEmail, String primaryAdminName) {}

    /** Payload of platform.tenant.status-changed.v1. */
    record TenantStatusChanged(UUID tenantId, String code, String toStatus) {}

    @Override
    public String name() {
        return "identity-tenant-sync";
    }

    @Override
    public boolean handles(String eventType) {
        return TENANT_CREATED.equals(eventType) || TENANT_STATUS_CHANGED.equals(eventType);
    }

    @Override
    public void handle(EventEnvelope event) {
        if (TENANT_CREATED.equals(event.type())) {
            TenantCreated e = event.dataAs(TenantCreated.class);
            provisioning.tenantCreated(e.tenantId(), e.code(), e.status(), e.primaryAdminEmail(), e.primaryAdminName());
        } else {
            TenantStatusChanged e = event.dataAs(TenantStatusChanged.class);
            provisioning.tenantStatusChanged(e.tenantId(), e.code(), e.toStatus());
        }
    }
}
