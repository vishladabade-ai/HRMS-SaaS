package com.hrms.common.audit.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Default until the outbox exists: logs each event once its transaction has committed. */
public class LoggingAuditEventPublisher implements AuditEventPublisher {

    private static final Logger log = LoggerFactory.getLogger("hrms.audit");

    @Override
    public void publish(AuditEvent event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    write(event);
                }
            });
        } else {
            write(event);
        }
    }

    private static void write(AuditEvent event) {
        log.info(
                "AUDIT {} {}/{} tenant={} actor={} trace={} changes={}",
                event.action(),
                event.entityType(),
                event.entityId(),
                event.tenantId(),
                event.actorId(),
                event.traceId(),
                event.changes());
    }
}
