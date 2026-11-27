package com.hrms.common.events.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrms.common.events.EventActorResolver;
import com.hrms.common.events.EventPublisher;
import com.hrms.common.tenant.TenantContext;
import com.hrms.common.web.id.UuidV7;
import com.hrms.common.web.trace.TraceIds;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Inserts into {@code outbox_event} through JDBC on the transaction's own connection. JDBC rather
 * than JPA so it also works from inside Hibernate flush events (audit), where persisting another
 * entity is not allowed.
 */
public class OutboxEventPublisher implements EventPublisher {

    static final Pattern TYPE = Pattern.compile("^[a-z][a-z0-9-]*(\\.[a-z][a-z0-9-]*){2,}\\.v[0-9]+$");

    private static final String INSERT = "insert into outbox_event (id, event_type, source, tenant_id, subject,"
            + " occurred_at, correlation_id, actor_id, payload, status, attempts, next_attempt_at)"
            + " values (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, ?)";

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final EventActorResolver actors;
    private final Clock clock;
    private final String source;

    public OutboxEventPublisher(
            JdbcTemplate jdbc, ObjectMapper mapper, EventActorResolver actors, Clock clock, String source) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.actors = actors;
        this.clock = clock;
        this.source = source;
    }

    @Override
    public UUID publish(String type, String subject, Object data) {
        return publish(type, subject, data, TenantContext.current().orElse(null));
    }

    @Override
    public UUID publish(String type, String subject, Object data, UUID tenantId) {
        if (type == null || !TYPE.matcher(type).matches()) {
            throw new IllegalArgumentException(
                    "Event type must look like '<service>.<aggregate>.<event>.v<n>', got '" + type + "'");
        }
        if (subject == null || subject.isBlank() || subject.length() > 200) {
            throw new IllegalArgumentException("Event subject must be 1-200 characters");
        }
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException(
                    "Events must be published inside the transaction that makes the change (" + type + ")");
        }
        UUID id = UuidV7.generate();
        Timestamp now = Timestamp.from(Instant.now(clock));
        String correlation = TraceIds.current();
        jdbc.update(
                INSERT,
                Uuids.toBytes(id),
                type,
                source,
                Uuids.toBytes(tenantId),
                subject,
                now,
                correlation != null && correlation.length() <= 64 ? correlation : null,
                Uuids.toBytes(actors.currentActor().orElse(null)),
                toJson(data),
                now);
        return id;
    }

    private String toJson(Object data) {
        try {
            return mapper.writeValueAsString(data == null ? java.util.Map.of() : data);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Event payload is not serializable to JSON", e);
        }
    }
}
