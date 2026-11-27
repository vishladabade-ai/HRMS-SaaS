package com.hrms.common.tenant;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import java.util.UUID;
import org.hibernate.annotations.TenantId;

/**
 * Base class for every tenant-owned entity (ADR 0001).
 *
 * <p>Hibernate fills {@code tenant_id} from {@link TenantContext} on insert and adds
 * {@code tenant_id = ?} to every query on this entity. Code never sets or filters it by hand.
 *
 * <p>Table convention (Flyway): {@code tenant_id BINARY(16) NOT NULL} as the first column of the
 * primary key {@code (tenant_id, id)}, composite foreign keys {@code (tenant_id, x_id)}, and every
 * index leading with {@code tenant_id}.
 */
@MappedSuperclass
public abstract class TenantEntity implements TenantScoped {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID tenantId;

    @Override
    public UUID getTenantId() {
        return tenantId;
    }

    /** Refuse to write tenant data when no tenant is set, instead of writing a placeholder tenant. */
    @PrePersist
    void requireTenantOnInsert() {
        TenantContext.require();
    }
}
