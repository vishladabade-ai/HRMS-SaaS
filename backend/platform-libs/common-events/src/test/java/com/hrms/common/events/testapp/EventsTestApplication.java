package com.hrms.common.events.testapp;

import com.hrms.common.events.EventEnvelope;
import com.hrms.common.events.EventHandler;
import com.hrms.common.tenant.TenantContext;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class EventsTestApplication {

    /** Records what it saw, including the tenant it ran as. */
    public static class RecordingHandler implements EventHandler {
        public record Seen(UUID eventId, String type, UUID tenantInContext, String payloadName) {}

        public final List<Seen> seen = new CopyOnWriteArrayList<>();

        @Override
        public String name() {
            return "recording";
        }

        @Override
        public boolean handles(String type) {
            return type.startsWith("test.thing.");
        }

        @Override
        public void handle(EventEnvelope e) {
            Payload p = e.dataAs(Payload.class);
            seen.add(new Seen(e.id(), e.type(), TenantContext.current().orElse(null), p.name()));
        }
    }

    /** Fails the first N times per event, then succeeds. */
    public static class FlakyHandler implements EventHandler {
        public final Map<UUID, AtomicInteger> calls = new ConcurrentHashMap<>();
        public volatile int failTimes = 0;

        @Override
        public String name() {
            return "flaky";
        }

        @Override
        public boolean handles(String type) {
            return type.equals("test.thing.flaky.v1");
        }

        @Override
        public void handle(EventEnvelope e) {
            int n = calls.computeIfAbsent(e.id(), k -> new AtomicInteger()).incrementAndGet();
            if (n <= failTimes) {
                throw new IllegalStateException("simulated failure " + n);
            }
        }
    }

    public record Payload(String name, int amount) {}

    @Bean
    RecordingHandler recordingHandler() {
        return new RecordingHandler();
    }

    @Bean
    FlakyHandler flakyHandler() {
        return new FlakyHandler();
    }
}
