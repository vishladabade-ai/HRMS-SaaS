package com.hrms.common.audit.testapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.hrms.common.audit.actor.ActorContext;
import com.hrms.common.audit.event.AuditAction;
import com.hrms.common.audit.event.AuditEvent;
import com.hrms.common.audit.event.FieldChange;
import com.hrms.common.audit.testapp.AuditTestApplication.CapturingPublisher;
import com.hrms.common.tenant.TenantContext;
import com.hrms.common.test.db.HrmsIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.support.TransactionTemplate;

/** The S2-04 acceptance criteria, against a real MySQL. */
@HrmsIntegrationTest(
        properties = {
            "hrms.test.database=hrms_audit_test",
            "spring.jpa.hibernate.ddl-auto=create-drop",
            "spring.sql.init.mode=always",
            "spring.sql.init.schema-locations=classpath:META-INF/hrms/events-schema.sql",
            "hrms.events.dispatcher-enabled=false",
        })
class AuditIntegrationTest {

    private static final UUID TENANT_A = UUID.fromString("0193f2c4-0000-7000-8000-0000000000a1");
    private static final UUID ALICE = UUID.fromString("0193f2c4-0000-7000-8000-00000000a11c");

    @Autowired
    private PersonRepository people;

    @Autowired
    private CatalogItemRepository catalog;

    @Autowired
    private TransactionTemplate tx;

    @Autowired
    private CapturingPublisher audit;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    void auditEventsAreStoredInTheOutboxInTheSameTransaction() {
        Person p = createPriya();

        java.util.Map<String, Object> row = jdbc.queryForMap(
                "select event_type, subject, BIN_TO_UUID(tenant_id) tenant, BIN_TO_UUID(actor_id) actor,"
                        + " json_unquote(json_extract(payload, '$.action')) action,"
                        + " json_unquote(json_extract(payload, '$.changes.pan.after')) pan"
                        + " from outbox_event where subject = ?",
                "person/" + p.getId());
        assertThat(row.get("event_type")).isEqualTo("audit.entity.changed.v1");
        assertThat(row.get("tenant")).isEqualTo(TENANT_A.toString());
        assertThat(row.get("actor")).isEqualTo(ALICE.toString());
        assertThat(row.get("action")).isEqualTo("CREATE");
        assertThat(row.get("pan")).as("sensitive value masked in storage too").isEqualTo("***");
    }

    @Test
    void rolledBackChangeLeavesNoAuditRecord() {
        Throwable thrown = catchThrowable(() -> asAlice(() -> {
            people.save(new Person("Ghost", "ghost@acme.in", null, null));
            people.flush();
            throw new IllegalStateException("business rule failed after the write");
        }));

        assertThat(thrown).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject(
                        "select count(*) from outbox_event where json_unquote(json_extract(payload, '$.changes.name.after'))"
                                + " = 'Ghost'",
                        Integer.class))
                .isZero();
    }

    @BeforeEach
    void reset() {
        audit.clear();
    }

    /** Runs as tenant A and actor Alice. */
    private <T> T asAlice(java.util.function.Supplier<T> work) {
        return TenantContext.getAs(TENANT_A, () -> ActorContext.getAs(ALICE, () -> tx.execute(s -> work.get())));
    }

    private Person createPriya() {
        return asAlice(
                () -> people.save(new Person("Priya", "priya@acme.in", "ABCDE1234F", new BigDecimal("1200000"))));
    }

    @Test
    void createFillsAuditFieldsAndVersionZero() {
        Instant before = Instant.now().minusSeconds(1);

        Person p = createPriya();

        assertThat(p.getId().version()).as("UUIDv7").isEqualTo(7);
        assertThat(p.getCreatedBy()).isEqualTo(ALICE);
        assertThat(p.getUpdatedBy()).isEqualTo(ALICE);
        assertThat(p.getCreatedAt()).isAfter(before);
        assertThat(p.getVersion()).isZero();
        assertThat(p.getTenantId()).isEqualTo(TENANT_A);
    }

    @Test
    void createEventListsFieldsWithSensitiveOnesMasked() {
        Person p = createPriya();

        AuditEvent event = audit.events().getLast();
        assertThat(event.action()).isEqualTo(AuditAction.CREATE);
        assertThat(event.entityType()).isEqualTo("Person");
        assertThat(event.entityId()).isEqualTo(p.getId().toString());
        assertThat(event.tenantId()).isEqualTo(TENANT_A);
        assertThat(event.actorId()).isEqualTo(ALICE);
        assertThat(event.changes()).containsEntry("name", new FieldChange(null, "Priya"));
        assertThat(event.changes()).containsEntry("pan", new FieldChange(null, "***"));
        assertThat(event.changes()).containsEntry("salary", new FieldChange(null, "***"));
        assertThat(event.changes()).doesNotContainKeys("version", "createdAt", "updatedBy", "tenantId");
        assertThat(event.toString()).doesNotContain("ABCDE1234F").doesNotContain("1200000");
    }

    @Test
    void updateEventContainsOnlyChangedFields() {
        Person p = createPriya();
        audit.clear();

        asAlice(() -> {
            Person loaded = people.findById(p.getId()).orElseThrow();
            loaded.setEmail("priya.s@acme.in");
            loaded.setPan("ZZZZZ9999Z");
            return null;
        });

        AuditEvent event = audit.events().getLast();
        assertThat(event.action()).isEqualTo(AuditAction.UPDATE);
        assertThat(event.changes()).containsOnlyKeys("email", "pan");
        assertThat(event.changes().get("email")).isEqualTo(new FieldChange("priya@acme.in", "priya.s@acme.in"));
        assertThat(event.changes().get("pan")).isEqualTo(new FieldChange("***", "***"));
    }

    @Test
    void savingWithoutChangesProducesNoEvent() {
        Person p = createPriya();
        audit.clear();

        asAlice(() -> people.findById(p.getId()).orElseThrow());

        assertThat(audit.events()).isEmpty();
    }

    @Test
    void concurrentEditsConflict() {
        Person p = createPriya();
        Person copyOne = asAlice(() -> people.findById(p.getId()).orElseThrow());
        Person copyTwo = asAlice(() -> people.findById(p.getId()).orElseThrow());

        copyOne.setName("Priya S");
        asAlice(() -> people.save(copyOne));
        copyTwo.setName("Priya Sharma");
        Throwable thrown = catchThrowable(() -> asAlice(() -> people.save(copyTwo)));

        assertThat(thrown).isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(asAlice(() -> people.findById(p.getId()).orElseThrow().getName()))
                .isEqualTo("Priya S");
    }

    @Test
    void softDeleteHidesRowButKeepsIt() {
        Person p = createPriya();
        audit.clear();

        asAlice(() -> {
            people.findById(p.getId()).orElseThrow().markDeleted(Instant.now());
            return null;
        });

        assertThat(audit.events().getLast().action()).isEqualTo(AuditAction.SOFT_DELETE);
        assertThat(asAlice(() -> people.findById(p.getId())))
                .as("hidden from normal queries")
                .isEmpty();
        assertThat(asAlice(() -> people.countDeleted(TENANT_A.toString())))
                .as("still stored")
                .isEqualTo(1);
    }

    @Test
    void hardDeleteOfSoftDeletableIsRefused() {
        Person p = createPriya();

        Throwable thrown = catchThrowable(() -> asAlice(() -> {
            people.delete(people.findById(p.getId()).orElseThrow());
            people.flush();
            return null;
        }));

        assertThat(thrown).hasStackTraceContaining("use markDeleted()");
        assertThat(asAlice(() -> people.findById(p.getId()))).isPresent();
    }

    @Test
    void nonTenantEntityIsAuditedWithoutTenantAndCanBeHardDeleted() {
        CatalogItem item = ActorContext.getAs(ALICE, () -> tx.execute(s -> catalog.save(new CatalogItem("PAYROLL"))));
        tx.executeWithoutResult(s -> catalog.deleteById(item.getId()));

        assertThat(audit.events())
                .extracting(AuditEvent::action)
                .containsExactly(AuditAction.CREATE, AuditAction.DELETE);
        assertThat(audit.events().getFirst().tenantId()).isNull();
        assertThat(audit.events().getLast().actorId())
                .as("delete ran with no actor set")
                .isEqualTo(ActorContext.SYSTEM);
        assertThat(audit.events().getLast().changes()).containsEntry("code", new FieldChange("PAYROLL", null));
    }
}
