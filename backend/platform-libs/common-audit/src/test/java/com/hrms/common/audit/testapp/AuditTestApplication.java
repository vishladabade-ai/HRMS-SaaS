package com.hrms.common.audit.testapp;

import com.hrms.common.audit.event.AuditEvent;
import com.hrms.common.audit.event.AuditEventPublisher;
import com.hrms.common.audit.event.OutboxAuditEventPublisher;
import com.hrms.common.events.EventPublisher;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class AuditTestApplication {

    /** Records events for assertions, then passes them to the real outbox publisher. */
    public static class CapturingPublisher implements AuditEventPublisher {
        private final List<AuditEvent> events = new CopyOnWriteArrayList<>();
        private final AuditEventPublisher delegate;

        CapturingPublisher(AuditEventPublisher delegate) {
            this.delegate = delegate;
        }

        @Override
        public void publish(AuditEvent event) {
            events.add(event);
            delegate.publish(event);
        }

        public List<AuditEvent> events() {
            return events;
        }

        public void clear() {
            events.clear();
        }
    }

    @Bean
    CapturingPublisher capturingPublisher(EventPublisher events) {
        return new CapturingPublisher(new OutboxAuditEventPublisher(events));
    }
}
