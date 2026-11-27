package com.hrms.common.audit;

import com.hrms.common.web.id.UuidV7;
import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PreRemove;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Base for every HRMS entity. Provides:
 * <ul>
 *   <li>{@code id}: UUIDv7 assigned on construction (ADR 0007);</li>
 *   <li>{@code created_at/by}, {@code updated_at/by}: filled automatically (UTC);</li>
 *   <li>{@code version}: optimistic locking; a stale update fails with 409 VERSION_CONFLICT;</li>
 *   <li>{@code deleted_at}: soft delete for entities annotated {@link SoftDeletable}.</li>
 * </ul>
 * Every change produces an {@code AuditEvent} with the changed fields. Tenant data extends
 * {@link TenantAuditedEntity} instead.
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class AuditedEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID id = UuidV7.generate();

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID createdBy;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false, columnDefinition = "BINARY(16)")
    private UUID updatedBy;

    /** Wrapper type on purpose: null tells Spring Data the entity is new, so save() persists without a select. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    public UUID getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public UUID getUpdatedBy() {
        return updatedBy;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** Soft delete. Save the entity afterwards. Only for {@link SoftDeletable} entities. */
    public void markDeleted(Instant when) {
        requireSoftDeletable();
        if (deletedAt == null) {
            deletedAt = when;
        }
    }

    /** Undo a soft delete. */
    public void restore() {
        requireSoftDeletable();
        deletedAt = null;
    }

    /** Soft-deletable data must never be physically removed through JPA by accident. */
    @PreRemove
    void preventHardDeleteOfSoftDeletable() {
        if (getClass().isAnnotationPresent(SoftDeletable.class)) {
            throw new IllegalStateException(
                    getClass().getSimpleName() + " is @SoftDeletable: use markDeleted() instead of delete()");
        }
    }

    private void requireSoftDeletable() {
        if (!getClass().isAnnotationPresent(SoftDeletable.class)) {
            throw new IllegalStateException(getClass().getSimpleName() + " is not @SoftDeletable");
        }
    }
}
