package com.hrms.common.events.testapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hrms.common.events.EventPublisher;
import com.hrms.common.events.outbox.OutboxDispatcher;
import com.hrms.common.events.testapp.EventsTestApplication.FlakyHandler;
import com.hrms.common.events.testapp.EventsTestApplication.Payload;
import com.hrms.common.events.testapp.EventsTestApplication.RecordingHandler;
import com.hrms.common.tenant.TenantContext;
import com.hrms.common.test.TestIds;
import com.hrms.common.test.db.HrmsIntegrationTest;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** The S2-05 acceptance criteria, against a real MySQL. */
@HrmsIntegrationTest(
        properties = {
            "hrms.test.database=hrms_events_test",
            "spring.sql.init.mode=always",
            "spring.sql.init.schema-locations=classpath:META-INF/hrms/events-schema.sql",
            "hrms.events.dispatcher-enabled=false", // tests drive the dispatcher directly
            "hrms.events.max-attempts=3",
            "hrms.events.initial-backoff=0s",
            "spring.application.name=events-test",
        })
class OutboxIntegrationTest {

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
    private FlakyHandler flaky;

    @BeforeEach
    void reset() {
        jdbc.update("delete from outbox_event");
        jdbc.update("delete from processed_event");
        recording.seen.clear();
        flaky.calls.clear();
        flaky.failTimes = 0;
    }

    private UUID publish(String type, UUID tenant) {
        return TenantContext.getAs(tenant, () -> tx.execute(s -> events.publish(type, "thing/1", new Payload("x", 7))));
    }

    private Map<String, Object> row(UUID id) {
        return jdbc.queryForMap(
                "select status, attempts, source, event_type, json_unquote(json_extract(payload, '$.name')) name,"
                        + " last_error from outbox_event where id = UUID_TO_BIN(?)",
                id.toString());
    }

    @Test
    void publishedEventIsStoredPendingWithEnvelopeFields() {
        UUID tenant = TestIds.tenant();

        UUID id = publish("test.thing.created.v1", tenant);

        Map<String, Object> row = row(id);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("source")).isEqualTo("events-test");
        assertThat(row.get("name")).isEqualTo("x");
        assertThat(id.version()).isEqualTo(7);
    }

    @Test
    void rolledBackTransactionLeavesNoEvent() {
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
                    events.publish("test.thing.created.v1", "thing/1", new Payload("lost", 1));
                    throw new IllegalStateException("business failure");
                }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(jdbc.queryForObject("select count(*) from outbox_event", Integer.class))
                .isZero();
    }

    @Test
    void publishingOutsideATransactionIsRefused() {
        assertThatThrownBy(() -> events.publish("test.thing.created.v1", "thing/1", Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("inside the transaction");
    }

    @Test
    void invalidEventTypesAreRejected() {
        assertThatThrownBy(() -> tx.execute(s -> events.publish("EmployeeCreated", "x/1", Map.of())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tx.execute(s -> events.publish("corehr.employee.created", "x/1", Map.of())))
                .as("version suffix required")
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void dispatcherDeliversToHandlerAsTheEventsTenant() {
        UUID tenant = TestIds.tenant();
        UUID id = publish("test.thing.created.v1", tenant);

        assertThat(dispatcher.dispatchOnce()).isEqualTo(1);

        assertThat(recording.seen).singleElement().satisfies(seen -> {
            assertThat(seen.eventId()).isEqualTo(id);
            assertThat(seen.tenantInContext()).isEqualTo(tenant);
            assertThat(seen.payloadName()).isEqualTo("x");
        });
        assertThat(row(id).get("status")).isEqualTo("DELIVERED");
        assertThat(TenantContext.current())
                .as("context restored after handling")
                .isEmpty();
    }

    @Test
    void eventsWithoutHandlersAreMarkedDelivered() {
        UUID id = publish("other.thing.created.v1", TestIds.tenant());

        dispatcher.dispatchOnce();

        assertThat(row(id).get("status")).isEqualTo("DELIVERED");
        assertThat(recording.seen).isEmpty();
    }

    @Test
    void failingHandlerIsRetriedAndSucceedsLater() {
        flaky.failTimes = 1;
        UUID id = publish("test.thing.flaky.v1", TestIds.tenant());

        dispatcher.dispatchOnce();
        Map<String, Object> afterFailure = row(id);
        assertThat(afterFailure.get("status")).isEqualTo("PENDING");
        assertThat(afterFailure.get("attempts")).isEqualTo(1);
        assertThat((String) afterFailure.get("last_error")).contains("flaky").contains("simulated failure 1");

        dispatcher.dispatchOnce();
        assertThat(row(id).get("status")).isEqualTo("DELIVERED");
        assertThat(recording.seen)
                .as("the handler that succeeded the first time is not run again")
                .hasSize(1);
    }

    @Test
    void handlerNeverRunsTwiceForTheSameEvent() {
        UUID id = publish("test.thing.created.v1", TestIds.tenant());
        dispatcher.dispatchOnce();

        jdbc.update("update outbox_event set status = 'PENDING' where id = UUID_TO_BIN(?)", id.toString());
        dispatcher.dispatchOnce();

        assertThat(recording.seen).hasSize(1);
        assertThat(row(id).get("status")).isEqualTo("DELIVERED");
    }

    @Test
    void eventBecomesDeadAfterMaxAttemptsAndCanBeRetried() {
        flaky.failTimes = 100;
        UUID id = publish("test.thing.flaky.v1", TestIds.tenant());

        for (int i = 0; i < 3; i++) {
            dispatcher.dispatchOnce();
        }
        assertThat(row(id).get("status")).isEqualTo("DEAD");
        assertThat(row(id).get("attempts")).isEqualTo(3);
        assertThat(dispatcher.dispatchOnce())
                .as("dead events are not picked up")
                .isZero();

        flaky.failTimes = 0;
        assertThat(dispatcher.retryDead(id)).isTrue();
        dispatcher.dispatchOnce();
        assertThat(row(id).get("status")).isEqualTo("DELIVERED");
    }

    @Test
    void concurrentDispatchersDeliverEachEventExactlyOnce() throws Exception {
        for (int i = 0; i < 40; i++) {
            publish("test.thing.created.v1", TestIds.tenant());
        }

        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            Callable<Integer> drain = () -> {
                int total = 0;
                int n;
                while ((n = dispatcher.dispatchOnce()) > 0) {
                    total += n;
                }
                return total;
            };
            int claimed = 0;
            for (Future<Integer> f : pool.invokeAll(java.util.List.of(drain, drain, drain, drain))) {
                claimed += f.get();
            }
            assertThat(claimed).isEqualTo(40);
        } finally {
            pool.shutdown();
        }

        assertThat(recording.seen).hasSize(40);
        assertThat(recording.seen.stream().map(s -> s.eventId()).distinct()).hasSize(40);
        assertThat(jdbc.queryForObject("select count(*) from outbox_event where status <> 'DELIVERED'", Integer.class))
                .isZero();
    }

    @Test
    void expiredLeaseIsReclaimedAfterAWorkerCrash() {
        UUID id = publish("test.thing.created.v1", TestIds.tenant());
        jdbc.update(
                "update outbox_event set status = 'PROCESSING', locked_until = UTC_TIMESTAMP(6) - INTERVAL 1 MINUTE"
                        + " where id = UUID_TO_BIN(?)",
                id.toString());

        assertThat(dispatcher.dispatchOnce()).isEqualTo(1);
        assertThat(row(id).get("status")).isEqualTo("DELIVERED");
    }
}
