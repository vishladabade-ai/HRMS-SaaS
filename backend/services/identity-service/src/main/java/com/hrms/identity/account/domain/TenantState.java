package com.hrms.identity.account.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** identity-service's copy of a tenant's status (owned by platform-service, synced by events). */
@Entity
@Table(name = "tenant_state")
public class TenantState {

    /** Statuses whose users must not log in (FRD 01 PLT-005). */
    static final Set<String> LOGIN_BLOCKED = Set.of("SUSPENDED", "CLOSED");

    @Id
    @Column(name = "tenant_id", columnDefinition = "BINARY(16)")
    private UUID tenantId;

    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 12)
    private String status;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TenantState() {}

    public TenantState(UUID tenantId, String code, String status, Instant now) {
        this.tenantId = tenantId;
        this.code = code;
        this.status = status;
        this.updatedAt = now;
    }

    public void update(String newStatus, Instant now) {
        this.status = newStatus;
        this.updatedAt = now;
    }

    public boolean allowsLogin() {
        return !LOGIN_BLOCKED.contains(status);
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getCode() {
        return code;
    }

    public String getStatus() {
        return status;
    }
}
