package com.hrms.platform.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrms.common.test.TestIds;
import com.hrms.common.test.db.HrmsIntegrationTest;
import com.hrms.common.test.security.TestJwt;
import com.hrms.common.test.security.TestJwtConfiguration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Tenant management API, against MySQL with the real migrations. */
@HrmsIntegrationTest(properties = {"hrms.test.database=hrms_platform_test", "hrms.events.dispatcher-enabled=false"})
@AutoConfigureMockMvc
@Import(TestJwtConfiguration.class)
class TenantApiTest {

    static final UUID OWNER_ID = TestIds.user();
    static final String OWNER = TestJwt.platformUser()
            .user(OWNER_ID)
            .perms(
                    "platform.tenant.view",
                    "platform.tenant.create",
                    "platform.tenant.update",
                    "platform.tenant.suspend")
            .bearer();
    static final String SUPPORT =
            TestJwt.platformUser().perms("platform.tenant.view").bearer();
    static final String TENANT_ADMIN = TestJwt.tenantUser(TestIds.tenant())
            .perms("platform.tenant.view", "org.settings.configure")
            .bearer();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    private static String uniqueCode() {
        return "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static String body(String code, String plan) {
        return """
                {"code":"%s","name":"Acme Pvt Ltd","legalName":"Acme Private Limited","country":"IN",
                 "planCode":"%s","primaryAdmin":{"email":"Asha.Rao@Acme.IN","name":"Asha Rao"},
                 "companyDomain":"acme.in"}"""
                .formatted(code, plan);
    }

    private ResultActions register(String token, String content) throws Exception {
        return mvc.perform(post("/api/v1/platform/tenants")
                .header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(content));
    }

    private JsonNode registered(String plan) throws Exception {
        String response = register(OWNER, body(uniqueCode(), plan))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(response).path("data");
    }

    private ResultActions action(String id, String action, String reason) throws Exception {
        return mvc.perform(post("/api/v1/platform/tenants/" + id + "/actions/" + action)
                .header("Authorization", OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"" + reason + "\"}"));
    }

    // ---------------------------------------------------------------- create

    @Test
    void registersTenantOnTrialWithSubscriptionHistoryAndEvent() throws Exception {
        String code = uniqueCode();

        register(OWNER, body(code, "TRIAL"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.status").value("TRIAL"))
                .andExpect(jsonPath("$.data.primaryAdmin.email").value("asha.rao@acme.in"))
                .andExpect(jsonPath("$.data.subscription.planCode").value("TRIAL"))
                .andExpect(jsonPath("$.data.subscription.status").value("TRIALING"))
                .andExpect(jsonPath("$.data.subscription.periodEnd")
                        .value(LocalDate.now().plusDays(14).toString()))
                .andExpect(jsonPath("$.data.version").value(0));

        Map<String, Object> event = jdbc.queryForMap(
                "select BIN_TO_UUID(tenant_id) tenant, json_unquote(json_extract(payload, '$.code')) code,"
                        + " json_unquote(json_extract(payload, '$.planCode')) plan from outbox_event"
                        + " where event_type = 'platform.tenant.created.v1'"
                        + " and json_unquote(json_extract(payload, '$.code')) = ?",
                code);
        assertThat(event.get("plan")).isEqualTo("TRIAL");
        String tenantId = (String) event.get("tenant");

        mvc.perform(get("/api/v1/platform/tenants/" + tenantId + "/status-history")
                        .header("Authorization", OWNER))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].toStatus").value("TRIAL"))
                .andExpect(jsonPath("$.data[0].changedBy").value(OWNER_ID.toString()));
    }

    @Test
    void paidPlanStartsActiveForOneMonthAtThePlanPrice() throws Exception {
        JsonNode t = registered("GROWTH");

        assertThat(t.path("status").asText()).isEqualTo("ACTIVE");
        assertThat(t.path("subscription").path("status").asText()).isEqualTo("ACTIVE");
        assertThat(t.path("subscription").path("periodEnd").asText())
                .isEqualTo(LocalDate.now().plusMonths(1).toString());
        assertThat(t.path("subscription").path("price").path("amount").asText()).isEqualTo("120.00");
    }

    @Test
    void invalidAndMissingFieldsAre400WithFieldDetails() throws Exception {
        register(
                        OWNER,
                        """
                        {"code":"Ab","name":"","country":"India","planCode":"TRIAL",
                         "primaryAdmin":{"email":"not-an-email","name":"X"}}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath(
                        "$.error.details[*].field", hasItems("code", "name", "country", "primaryAdmin.email")));
        register(OWNER, "{\"code\":\"acme-x\",\"name\":\"Acme\",\"planCode\":\"TRIAL\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("primaryAdmin"));
        register(OWNER, "{not json")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void duplicateCodeIs409() throws Exception {
        String code = uniqueCode();
        register(OWNER, body(code, "TRIAL")).andExpect(status().isCreated());

        register(OWNER, body(code, "GROWTH"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("TENANT_CODE_TAKEN"));
    }

    @Test
    void concurrentRegistrationsOfOneCodeCreateExactlyOneTenant() throws Exception {
        String code = uniqueCode();
        Callable<Integer> attempt = () ->
                register(OWNER, body(code, "TRIAL")).andReturn().getResponse().getStatus();

        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Integer> statuses = pool.invokeAll(List.of(attempt, attempt, attempt, attempt)).stream()
                    .map(TenantApiTest::await)
                    .toList();
            assertThat(statuses).containsOnlyOnce(201);
            assertThat(statuses.stream().filter(s -> s != 201)).allMatch(s -> s == 409);
        } finally {
            pool.shutdown();
        }
        assertThat(jdbc.queryForObject("select count(*) from tenant where code = ?", Integer.class, code))
                .isEqualTo(1);
    }

    @Test
    void reservedCodeAndUnavailablePlanAre422() throws Exception {
        register(OWNER, body("admin", "TRIAL"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("TENANT_CODE_RESERVED"));
        register(OWNER, body(uniqueCode(), "NO_SUCH_PLAN"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("PLAN_NOT_AVAILABLE"));
    }

    // ---------------------------------------------------------------- access control

    @Test
    void noTokenIs401() throws Exception {
        mvc.perform(get("/api/v1/platform/tenants")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/platform/tenants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(uniqueCode(), "TRIAL")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void supportCanViewButNotCreateOrSuspend() throws Exception {
        JsonNode t = registered("TRIAL");

        mvc.perform(get("/api/v1/platform/tenants/" + t.path("id").asText()).header("Authorization", SUPPORT))
                .andExpect(status().isOk());
        register(SUPPORT, body(uniqueCode(), "TRIAL"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PERMISSION_DENIED"));
        mvc.perform(post("/api/v1/platform/tenants/" + t.path("id").asText() + "/actions/suspend")
                        .header("Authorization", SUPPORT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"trying to suspend\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void tenantUsersCannotSeeOtherTenantsEvenWithAPlatformPermissionInTheirToken() throws Exception {
        mvc.perform(get("/api/v1/platform/tenants").header("Authorization", TENANT_ADMIN))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- read

    @Test
    void unknownTenantIs404AndMalformedIdIs400() throws Exception {
        mvc.perform(get("/api/v1/platform/tenants/" + UUID.randomUUID()).header("Authorization", OWNER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("TENANT_NOT_FOUND"));
        mvc.perform(get("/api/v1/platform/tenants/not-a-uuid").header("Authorization", OWNER))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listFiltersSearchesAndPagesInTheDatabase() throws Exception {
        String marker = "zq" + UUID.randomUUID().toString().substring(0, 6);
        for (int i = 0; i < 3; i++) {
            register(OWNER, body(marker + i, i == 0 ? "GROWTH" : "TRIAL")).andExpect(status().isCreated());
        }

        mvc.perform(get("/api/v1/platform/tenants")
                        .header("Authorization", OWNER)
                        .param("q", marker)
                        .param("filter", "status:eq:TRIAL")
                        .param("sort", "code,asc")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].code").value(marker + "1"))
                .andExpect(jsonPath("$.meta.totalElements").value(2))
                .andExpect(jsonPath("$.meta.totalPages").value(2));

        mvc.perform(get("/api/v1/platform/tenants")
                        .header("Authorization", OWNER)
                        .param("q", marker)
                        .param("filter", "status:in:TRIAL,ACTIVE"))
                .andExpect(jsonPath("$.meta.totalElements").value(3))
                .andExpect(jsonPath("$.data[*].code", everyItem(org.hamcrest.Matchers.startsWith(marker))));
    }

    @Test
    void emptyResultIsAnEmptyPageNotAnError() throws Exception {
        mvc.perform(get("/api/v1/platform/tenants")
                        .header("Authorization", OWNER)
                        .param("q", "nothing-matches-" + UUID.randomUUID()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0))
                .andExpect(jsonPath("$.meta.totalElements").value(0));
    }

    @Test
    void badListQueriesAre400() throws Exception {
        mvc.perform(get("/api/v1/platform/tenants")
                        .header("Authorization", OWNER)
                        .param("filter", "status:eq:BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].code").value("INVALID_VALUE"));
        mvc.perform(get("/api/v1/platform/tenants")
                        .header("Authorization", OWNER)
                        .param("filter", "status:like:TR"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].code").value("UNSUPPORTED_OPERATOR"));
        mvc.perform(get("/api/v1/platform/tenants")
                        .header("Authorization", OWNER)
                        .param("sort", "primaryAdminEmail"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/platform/tenants")
                        .header("Authorization", OWNER)
                        .param("size", "201"))
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- update & status

    @Test
    void updateNeedsTheCurrentVersion() throws Exception {
        JsonNode t = registered("TRIAL");
        String id = t.path("id").asText();

        mvc.perform(patch("/api/v1/platform/tenants/" + id)
                        .header("Authorization", OWNER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"name\":\"Acme India\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Acme India"))
                .andExpect(jsonPath("$.data.legalName").doesNotExist())
                .andExpect(jsonPath("$.data.version").value(1));
        mvc.perform(patch("/api/v1/platform/tenants/" + id)
                        .header("Authorization", OWNER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"name\":\"Stale edit\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
    }

    @Test
    void suspendAndReactivateWithReasonsAndHistory() throws Exception {
        String id = registered("TRIAL").path("id").asText();

        action(id, "suspend", "Payment overdue")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUSPENDED"));
        action(id, "suspend", "Second time")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATUS_TRANSITION"));
        action(id, "reactivate", "Payment received")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("TRIAL"));
        action(id, "reactivate", "Not suspended").andExpect(status().isConflict());

        mvc.perform(get("/api/v1/platform/tenants/" + id + "/status-history").header("Authorization", OWNER))
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].toStatus").value("TRIAL"))
                .andExpect(jsonPath("$.data[0].reason").value("Payment received"))
                .andExpect(jsonPath("$.data[1].reason").value("Payment overdue"));
        assertThat(jdbc.queryForObject(
                        "select count(*) from outbox_event where event_type = 'platform.tenant.status-changed.v1'"
                                + " and tenant_id = UUID_TO_BIN(?)",
                        Integer.class,
                        id))
                .isEqualTo(2);
    }

    @Test
    void reasonIsMandatory() throws Exception {
        String id = registered("TRIAL").path("id").asText();

        action(id, "suspend", "no")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("reason"));
    }

    // ---------------------------------------------------------------- entitlements

    @Test
    void entitlementsAreThePlanModulesPlusDependenciesAndAlwaysIncluded() throws Exception {
        String id = registered("GROWTH").path("id").asText();

        mvc.perform(get("/api/v1/platform/tenants/" + id + "/entitlements").header("Authorization", OWNER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planCode").value("GROWTH"))
                .andExpect(jsonPath("$.data.loginAllowed").value(true))
                .andExpect(jsonPath("$.data.writesAllowed").value(true))
                .andExpect(jsonPath(
                        "$.data.modules", hasItems("PAYROLL", "CORE_HR", "ORGANIZATION", "ACCESS", "SECURITY_AUDIT")))
                .andExpect(jsonPath("$.data.limits.maxEmployees").value(1500));

        action(id, "suspend", "Contract ended").andExpect(status().isOk());
        mvc.perform(get("/api/v1/platform/tenants/" + id + "/entitlements").header("Authorization", OWNER))
                .andExpect(jsonPath("$.data.loginAllowed").value(false))
                .andExpect(jsonPath("$.data.writesAllowed").value(false))
                .andExpect(jsonPath("$.data.tenantStatus", is("SUSPENDED")));
    }

    private static <T> T await(Future<T> f) {
        try {
            return f.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
