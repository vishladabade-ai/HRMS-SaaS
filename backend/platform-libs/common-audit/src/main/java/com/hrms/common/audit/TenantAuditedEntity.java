package com.hrms.common.audit;

import com.hrms.common.tenant.TenantContext;
import com.hrms.common.tenant.TenantScoped;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import java.util.UUID;
import org.hibernate.annotations.TenantId;

/**
 * Base for tenant-owned entities: everything in {@link AuditedEntity} plus {@code tenant_id}, handled
 * by Hibernate {@code @TenantId} and protected by the SQL tenant guard (ADR 0001).
 */
@MappedSuperclass
public abstract class TenantAuditedEntity extends AuditedEntity implements TenantScoped {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID tenantId;

    @Override
    public UUID getTenantId() {
        return tenantId;
    }

    @PrePersist
    void requireTenantOnInsert() {
        TenantContext.require();
    }
}
