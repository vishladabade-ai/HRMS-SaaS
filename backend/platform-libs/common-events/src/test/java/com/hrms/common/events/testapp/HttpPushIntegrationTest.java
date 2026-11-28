package com.hrms.common.events.testapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrms.common.events.EventEnvelope;
import com.hrms.common.events.EventPublisher;
import com.hrms.common.events.http.EventSignature;
import com.hrms.common.events.outbox.OutboxDispatcher;
import com.hrms.common.events.testapp.EventsTestApplication.Payload;
import com.hrms.common.events.testapp.EventsTestApplication.RecordingHandler;
import com.hrms.common.tenant.TenantContext;
import com.hrms.common.test.TestIds;
import com.hrms.common.test.db.HrmsIntegrationTest;
import com.hrms.common.web.id.UuidV7;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/** Sending to and receiving from other services over HTTP, end to end on MySQL. */
@HrmsIntegrationTest(
        properties = {
            "hrms.test.database=hrms_events_http_test",
            "spring.sql.init.mode=always",
            "spring.sql.init.schema-locations=classpath:META-INF/hrms/events-schema.sql",
            "hrms.events.dispatcher-enabled=false",
            "hrms.events.max-attempts=3",
            "hrms.events.initial-backoff=0s",
            "spring.application.name=events-test",
            "hrms.events.http.receiver.enabled=true",
            "hrms.events.http.receiver.secrets.platform-service=platform-shared-secret-1",
        })
@AutoConfigureMockMvc
class HttpPushIntegrationTest {

    static final StubReceiver STUB = new StubReceiver();
    static final String PLATFORM_SECRET = "platform-shared-secret-1";

    @DynamicPropertySource
    static void stub(DynamicPropertyRegistry registry) {
        // All fields of a list entry must come from one property source (Spring Boot does not merge list items)
        registry.add("hrms.events.http.subscriptions[0].name", () -> "stub");
        registry.add("hrms.events.http.subscriptions[0].url", STUB::url);
        registry.add("hrms.events.http.subscriptions[0].event-types[0]", () -> "push.thing.*");
        registry.add("hrms.events.http.subscriptions[0].secret", () -> "stub-shared-secret-123");
    }

    @AfterAll
    static void stop() {
        STUB.close();
    }

    @Autowired
    private EventPublisher events;

    @Autowired
    private OutboxDispatcher dispatcher;

    @Autowired
    private TransactionTemplate tx;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RecordingHandler recording;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private MockMvc mvc;

    @BeforeEach
    void reset() {
        jdbc.update("delete from outbox_event");
        jdbc.update("delete from processed_event");
        STUB.received.clear();
        STUB.status = 202;
        recording.seen.clear();
    }

    private String statusOf(UUID id) {
        return jdbc.queryForObject(
                "select status from outbox_event where id = UUID_TO_BIN(?)", String.class, id.toString());
    }

    // ---------------------------------------------------------------- sending

    @Test
    void ownEventsArePushedSignedAndMarkedDelivered() throws Exception {
        UUID tenant = TestIds.tenant();
        UUID id = TenantContext.getAs(
                tenant, () -> tx.execute(s -> events.publish("push.thing.created.v1", "thing/1", new Payload("x", 3))));

        dispatcher.dispatchOnce();

        assertThat(STUB.received).hasSize(1);
        StubReceiver.Received r = STUB.received.getFirst();
        assertThat(r.headers().get("source")).isEqualTo("events-test");
        assertThat(EventSignature.verify(
                        "stub-shared-secret-123",
                        r.headers().get("timestamp"),
                        r.headers().get("signature"),
                        r.body(),
                        Instant.now(),
                        Duration.ofMinutes(5)))
                .as("receiver can verify the signature")
                .isTrue();
        EventEnvelope sent = json.readValue(r.body(), EventEnvelope.class);
        assertThat(sent.id()).isEqualTo(id);
        assertThat(sent.tenantId()).isEqualTo(tenant);
        assertThat(sent.dataAs(Payload.class).name()).isEqualTo("x");
        assertThat(statusOf(id)).isEqualTo("DELIVERED");
    }

    @Test
    void failedPushIsRetriedAndNotRepeatedAfterSuccess() {
        STUB.status = 503;
        UUID id = tx.execute(s -> events.publish("push.thing.created.v1", "thing/1", new Payload("x", 3)));

        dispatcher.dispatchOnce();
        assertThat(statusOf(id)).isEqualTo("PENDING");
        STUB.status = 202;
        dispatcher.dispatchOnce();
        assertThat(statusOf(id)).isEqualTo("DELIVERED");

        jdbc.update("update outbox_event set status = 'PENDING' where id = UUID_TO_BIN(?)", id.toString());
        dispatcher.dispatchOnce();
        assertThat(STUB.received)
                .as("one failed attempt + one success, no repeat")
                .hasSize(2);
    }

    @Test
    void eventsNotSubscribedToStayLocal() {
        tx.execute(s -> events.publish("test.thing.created.v1", "thing/1", new Payload("x", 3)));

        dispatcher.dispatchOnce();

        assertThat(STUB.received).isEmpty();
        assertThat(recording.seen).hasSize(1);
    }

    // ---------------------------------------------------------------- receiving

    private String envelope(UUID id, UUID tenant, String type, String source) {
        return """
                {"id":"%s","type":"%s","source":"%s","tenantId":"%s","subject":"tenant/%s","time":"2026-11-28T10:00:00Z",
                 "correlationId":"abc12345-corr","actorId":null,"data":{"name":"from-platform","amount":9}}"""
                .formatted(id, type, source, tenant, tenant);
    }

    private ResultActions send(String body, String source, String secret, long timestamp) throws Exception {
        return mvc.perform(post("/internal/events")
                .contentType(MediaType.APPLICATION_JSON)
                .header(EventSignature.SOURCE_HEADER, source)
                .header(EventSignature.TIMESTAMP_HEADER, Long.toString(timestamp))
                .header(EventSignature.SIGNATURE_HEADER, EventSignature.sign(secret, timestamp, body))
                .content(body));
    }

    private long now() {
        return Instant.now().getEpochSecond();
    }

    @Test
    void signedEventIsAcceptedStoredAndHandledLocallyAsItsTenant() throws Exception {
        UUID id = UuidV7.generate();
        UUID tenant = TestIds.tenant();

        send(
                        envelope(id, tenant, "test.thing.created.v1", "platform-service"),
                        "platform-service",
                        PLATFORM_SECRET,
                        now())
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.eventId").value(id.toString()))
                .andExpect(jsonPath("$.data.duplicate").value(false));

        assertThat(statusOf(id)).isEqualTo("PENDING");
        dispatcher.dispatchOnce();
        assertThat(recording.seen).singleElement().satisfies(seen -> {
            assertThat(seen.eventId()).isEqualTo(id);
            assertThat(seen.tenantInContext()).isEqualTo(tenant);
            assertThat(seen.payloadName()).isEqualTo("from-platform");
        });
    }

    @Test
    void duplicateDeliveryIsAcknowledgedButStoredOnce() throws Exception {
        UUID id = UuidV7.generate();
        String body = envelope(id, TestIds.tenant(), "test.thing.created.v1", "platform-service");

        send(body, "platform-service", PLATFORM_SECRET, now()).andExpect(status().isAccepted());
        send(body, "platform-service", PLATFORM_SECRET, now())
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.duplicate").value(true));

        assertThat(jdbc.queryForObject(
                        "select count(*) from outbox_event where id = UUID_TO_BIN(?)", Integer.class, id.toString()))
                .isEqualTo(1);
    }

    @Test
    void forgedStaleUnknownOrMismatchedSendersAre401() throws Exception {
        String body = envelope(UuidV7.generate(), TestIds.tenant(), "test.thing.created.v1", "platform-service");

        send(body, "platform-service", "wrong-secret-000000", now())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_SIGNATURE"));
        send(body, "platform-service", PLATFORM_SECRET, now() - 3600).andExpect(status().isUnauthorized());
        send(body, "unknown-service", PLATFORM_SECRET, now()).andExpect(status().isUnauthorized());
        mvc.perform(post("/internal/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
        String claimsOtherSource =
                envelope(UuidV7.generate(), TestIds.tenant(), "test.thing.created.v1", "payroll-service");
        send(claimsOtherSource, "platform-service", PLATFORM_SECRET, now()).andExpect(status().isUnauthorized());

        assertThat(jdbc.queryForObject("select count(*) from outbox_event", Integer.class))
                .isZero();
    }

    @Test
    void invalidEnvelopesAre400() throws Exception {
        send("{not json", "platform-service", PLATFORM_SECRET, now())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
        send("{\"source\":\"platform-service\",\"type\":\"Bad\"}", "platform-service", PLATFORM_SECRET, now())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details.length()").value(5));
    }

    @Test
    void receivedEventsAreNeverForwardedAgain() throws Exception {
        UUID id = UuidV7.generate();
        send(
                        envelope(id, TestIds.tenant(), "push.thing.created.v1", "platform-service"),
                        "platform-service",
                        PLATFORM_SECRET,
                        now())
                .andExpect(status().isAccepted());

        dispatcher.dispatchOnce();

        assertThat(STUB.received)
                .as("matches the subscription, but it is not our own event")
                .isEmpty();
        assertThat(statusOf(id)).isEqualTo("DELIVERED");
    }
}
