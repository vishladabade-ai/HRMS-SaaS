package com.hrms.common.events;

import java.util.UUID;

/**
 * Records events in the transactional outbox. Must be called inside the transaction that makes the
 * change: the event is stored if, and only if, the change commits.
 */
public interface EventPublisher {

    /** Publishes for the current tenant ({@code TenantContext}, may be none) and returns the event id. */
    UUID publish(String type, String subject, Object data);

    /** Publishes with an explicit tenant, e.g. platform events about a tenant, or audit events. */
    UUID publish(String type, String subject, Object data, UUID tenantId);
}
