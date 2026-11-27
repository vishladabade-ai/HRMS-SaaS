package com.hrms.common.audit.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * What changed, on which record, by whom. Sent to audit-service (via the outbox from S2-05) and kept
 * append-only.
 *
 * @param tenantId null for platform-level (non-tenant) entities
 * @param changes changed fields only, in declaration order; noise fields (version, updated_*) excluded
 */
public record AuditEvent(
        UUID eventId,
        AuditAction action,
        String entityType,
        String entityId,
        UUID tenantId,
        UUID actorId,
        String traceId,
        Instant occurredAt,
        Map<String, FieldChange> changes) {

    public AuditEvent {
        changes = Map.copyOf(changes);
    }
}
