package com.hrms.common.audit.event;

import com.hrms.common.events.EventPublisher;
import java.util.Locale;

/**
 * Writes each audit event into the transactional outbox as {@code audit.entity.changed.v1}, in the
 * same transaction as the change: committed changes always have their audit record, rolled-back
 * changes never do. audit-service (Sprint 3) consumes them.
 */
public class OutboxAuditEventPublisher implements AuditEventPublisher {

    public static final String EVENT_TYPE = "audit.entity.changed.v1";

    private final EventPublisher events;

    public OutboxAuditEventPublisher(EventPublisher events) {
        this.events = events;
    }

    @Override
    public void publish(AuditEvent event) {
        String subject = event.entityType().toLowerCase(Locale.ROOT) + "/" + event.entityId();
        events.publish(EVENT_TYPE, subject, event, event.tenantId());
    }
}
