package com.hrms.platform.tenant.domain;

import com.hrms.common.web.id.UuidV7;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** One row per tenant status change, with reason and actor (PLT-004). Append-only. */
@Entity
@Immutable
@Table(name = "tenant_status_history")
public class TenantStatusChange {

    @Id
    @Column(columnDefinition = "BINARY(16)")
    private UUID id;

    @Column(name = "tenant_id", nullable = false, columnDefinition = "BINARY(16)")
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 12)
    private TenantStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 12)
    private TenantStatus toStatus;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    @Column(name = "changed_by", nullable = false, columnDefinition = "BINARY(16)")
    private UUID changedBy;

    protected TenantStatusChange() {}

    public TenantStatusChange(UUID tenantId, TenantStatus from, TenantStatus to, String reason, Instant at, UUID by) {
        this.id = UuidV7.generate();
        this.tenantId = tenantId;
        this.fromStatus = from;
        this.toStatus = to;
        this.reason = reason;
        this.changedAt = at;
        this.changedBy = by;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public TenantStatus getFromStatus() {
        return fromStatus;
    }

    public TenantStatus getToStatus() {
        return toStatus;
    }

    public String getReason() {
        return reason;
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    public UUID getChangedBy() {
        return changedBy;
    }
}
