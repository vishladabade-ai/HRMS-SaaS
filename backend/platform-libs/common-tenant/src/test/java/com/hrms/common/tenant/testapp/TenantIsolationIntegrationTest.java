package com.hrms.common.tenant.testapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hrms.common.tenant.TenantContext;
import com.hrms.common.tenant.TenantMissingException;
import com.hrms.common.tenant.guard.TenantIsolationViolationException;
import com.hrms.common.tenant.guard.TenantTableRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.task.TaskExecutor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** The S2-02 acceptance criteria, against a real MySQL. */
@SpringBootTest(
        properties = {
            "spring.jpa.hibernate.ddl-auto=create-drop",
            "hrms.tenant.public-paths=/api/public/**",
        })
@AutoConfigureMockMvc
class TenantIsolationIntegrationTest {

    private static final UUID TENANT_A = UUID.fromString("0193f2c4-0000-7000-8000-00000000000a");
    private static final UUID TENANT_B = UUID.fromString("0193f2c4-0000-7000-8000-00000000000b");

    @BeforeAll
    static void requireDatabase() {
        MySqlTestDatabase.assumeAvailable();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        MySqlTestDatabase.register(registry);
    }

    @Autowired
    private NoteRepository notes;

    @Autowired
    private TransactionTemplate tx;

    @Autowired
    private TenantTableRegistry registry;

    @Autowired
    private TaskExecutor taskExecutor;

    @Autowired
    private MockMvc mvc;

    @AfterEach
    void cleanUp() {
        TenantContext.runAs(TENANT_A, notes::deleteAll);
        TenantContext.runAs(TENANT_B, notes::deleteAll);
    }

    private Note saveAs(UUID tenant, String text) {
        return TenantContext.getAs(tenant, () -> tx.execute(s -> notes.save(new Note(text))));
    }

    private static List<Throwable> causeChain(Throwable t) {
        List<Throwable> chain = new ArrayList<>();
        for (Throwable c = t; c != null && !chain.contains(c); c = c.getCause()) {
            chain.add(c);
        }
        return chain;
    }

    @Test
    void registryKnowsTenantTables() {
        assertThat(registry.tables()).contains("note");
    }

    @Test
    void tenantsOnlySeeTheirOwnRows() {
        Note a = saveAs(TENANT_A, "a-note");
        saveAs(TENANT_B, "b-note");

        TenantContext.runAs(TENANT_A, () -> {
            assertThat(notes.findAll()).extracting(Note::getText).containsExactly("a-note");
            assertThat(notes.count()).isEqualTo(1);
            assertThat(notes.findByText("b-note")).isEmpty();
        });
        TenantContext.runAs(TENANT_B, () -> {
            assertThat(notes.findById(a.getId())).as("other tenant's id").isEmpty();
            assertThat(notes.existsById(a.getId())).isFalse();
        });
    }

    @Test
    void tenantIdIsStampedFromContext() {
        Note a = saveAs(TENANT_A, "stamped");

        assertThat(a.getTenantId()).isEqualTo(TENANT_A);
    }

    @Test
    void updatesAndDeletesStayInsideTheTenant() {
        saveAs(TENANT_A, "keep-a");
        Note b = saveAs(TENANT_B, "keep-b");

        TenantContext.runAs(TENANT_A, () -> tx.executeWithoutResult(s -> notes.renameAll("renamed")));
        TenantContext.runAs(TENANT_A, () -> tx.executeWithoutResult(s -> notes.deleteById(b.getId())));

        TenantContext.runAs(
                TENANT_B,
                () -> assertThat(notes.findAll()).extracting(Note::getText).containsExactly("keep-b"));
        TenantContext.runAs(
                TENANT_A,
                () -> assertThat(notes.findAll()).extracting(Note::getText).containsExactly("renamed"));
    }

    @Test
    void entityUpdateByIdWorks() {
        Note a = saveAs(TENANT_A, "before");

        TenantContext.runAs(
                TENANT_A,
                () -> tx.executeWithoutResult(s -> {
                    Note n = notes.findById(a.getId()).orElseThrow();
                    n.setText("after");
                }));

        TenantContext.runAs(TENANT_A, () -> assertThat(
                        notes.findById(a.getId()).orElseThrow().getText())
                .isEqualTo("after"));
    }

    @Test
    void writingWithoutTenantIsRefused() {
        Throwable thrown = catchThrowable(() -> tx.execute(s -> notes.save(new Note("orphan"))));

        assertThat(causeChain(thrown)).hasAtLeastOneElementOfType(TenantMissingException.class);
    }

    @Test
    void readingWithoutTenantReturnsNothing() {
        saveAs(TENANT_A, "hidden");

        assertThat(notes.count()).isZero();
    }

    @Test
    void unscopedNativeSqlIsBlocked() {
        saveAs(TENANT_A, "x");

        Throwable thrown = TenantContext.getAs(TENANT_A, () -> catchThrowable(notes::unsafeCountAll));

        assertThat(causeChain(thrown)).hasAtLeastOneElementOfType(TenantIsolationViolationException.class);
    }

    @Test
    void nativeWriteCannotTouchAnotherTenantsRow() {
        Note b = saveAs(TENANT_B, "b-only");

        Integer deletedByA = TenantContext.getAs(
                TENANT_A, () -> tx.execute(s -> notes.nativeDeleteById(b.getId().toString())));
        Integer deletedByB = TenantContext.getAs(
                TENANT_B, () -> tx.execute(s -> notes.nativeDeleteById(b.getId().toString())));

        assertThat(deletedByA).as("tenant A deleting B's row").isZero();
        assertThat(deletedByB).as("owner deleting own row").isEqualTo(1);
    }

    @Test
    void scopedNativeSqlIsAllowed() {
        saveAs(TENANT_A, "x");
        saveAs(TENANT_B, "y");

        TenantContext.runAs(TENANT_A, () -> assertThat(notes.countForTenant(TENANT_A.toString()))
                .isEqualTo(1));
    }

    @Test
    void asyncWorkKeepsTheTenant() throws Exception {
        CompletableFuture<UUID> seen = new CompletableFuture<>();

        TenantContext.runAs(TENANT_A, () -> taskExecutor.execute(() -> seen.complete(TenantContext.require())));

        assertThat(seen.get(5, TimeUnit.SECONDS)).isEqualTo(TENANT_A);
    }

    @Test
    void httpRequestUsesTenantHeader() throws Exception {
        saveAs(TENANT_A, "1");
        saveAs(TENANT_A, "2");
        saveAs(TENANT_B, "3");

        mvc.perform(get("/api/v1/notes/count").header("X-Tenant-Id", TENANT_A.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(2));
        mvc.perform(get("/api/v1/notes/count").header("X-Tenant-Id", TENANT_B.toString()))
                .andExpect(jsonPath("$.data").value(1));
    }

    @Test
    void httpWithoutTenantIs400() throws Exception {
        mvc.perform(get("/api/v1/notes/count"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("TENANT_REQUIRED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void httpWithMalformedTenantIs400() throws Exception {
        mvc.perform(get("/api/v1/notes/count").header("X-Tenant-Id", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_TENANT"));
        mvc.perform(get("/api/v1/notes/count").header("X-Tenant-Id", "00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_TENANT"));
    }

    @Test
    void publicPathsDoNotNeedTenant() throws Exception {
        mvc.perform(get("/api/public/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("no-tenant"));
    }

    @Test
    void contextIsClearedAfterEachRequest() throws Exception {
        mvc.perform(get("/api/v1/whoami").header("X-Tenant-Id", TENANT_A.toString()))
                .andExpect(jsonPath("$.data").value(TENANT_A.toString()));

        assertThat(TenantContext.current()).isEmpty();
    }
}
