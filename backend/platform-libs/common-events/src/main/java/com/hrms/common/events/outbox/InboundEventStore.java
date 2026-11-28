package com.hrms.common.events.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrms.common.events.EventEnvelope;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Stores an event received from another service in this service's outbox, under the sender's
 * event id, so local handlers run it with the usual retries and idempotency. Receiving the same
 * event twice stores it once.
 */
public class InboundEventStore {

    private static final String INSERT = "insert into outbox_event (id, event_type, source, tenant_id, subject,"
            + " occurred_at, correlation_id, actor_id, payload, status, attempts, next_attempt_at)"
            + " values (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, ?)";

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final Clock clock;

    public InboundEventStore(JdbcTemplate jdbc, ObjectMapper mapper, Clock clock) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.clock = clock;
    }

    /** @return false when this event id was already received (duplicate delivery) */
    public boolean store(EventEnvelope event) {
        try {
            jdbc.update(
                    INSERT,
                    Uuids.toBytes(event.id()),
                    event.type(),
                    event.source(),
                    Uuids.toBytes(event.tenantId()),
                    event.subject(),
                    Timestamp.from(event.time()),
                    event.correlationId(),
                    Uuids.toBytes(event.actorId()),
                    mapper.writeValueAsString(event.data()),
                    Timestamp.from(Instant.now(clock)));
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Event payload is not valid JSON", e);
        }
    }
}
