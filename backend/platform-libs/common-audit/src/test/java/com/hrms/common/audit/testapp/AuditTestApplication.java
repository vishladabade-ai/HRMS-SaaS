package com.hrms.common.audit.testapp;

import com.hrms.common.audit.event.AuditEvent;
import com.hrms.common.audit.event.AuditEventPublisher;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class AuditTestApplication {

    /** Captures events in memory instead of logging, so tests can assert on them. */
    public static class CapturingPublisher implements AuditEventPublisher {
        private final List<AuditEvent> events = new CopyOnWriteArrayList<>();

        @Override
        public void publish(AuditEvent event) {
            events.add(event);
        }

        public List<AuditEvent> events() {
            return events;
        }

        public void clear() {
            events.clear();
        }
    }

    @Bean
    CapturingPublisher capturingPublisher() {
        return new CapturingPublisher();
    }
}
