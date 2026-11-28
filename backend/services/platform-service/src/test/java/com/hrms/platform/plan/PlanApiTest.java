package com.hrms.platform.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrms.common.test.db.HrmsIntegrationTest;
import com.hrms.common.test.security.TestJwt;
import com.hrms.common.test.security.TestJwtConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@HrmsIntegrationTest(properties = {"hrms.test.database=hrms_platform_test", "hrms.events.dispatcher-enabled=false"})
@AutoConfigureMockMvc
@Import(TestJwtConfiguration.class)
class PlanApiTest {

    static final String OWNER = TestJwt.platformUser()
            .perms("platform.plan.configure", "platform.tenant.create", "platform.tenant.view")
            .bearer();
    static final String SUPPORT =
            TestJwt.platformUser().perms("platform.tenant.view").bearer();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    private static String uniqueCode() {
        return "P"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
    }

    private static String plan(String code, String modules) {
        return """
                {"code":"%s","name":"Custom","pricingModel":"PER_EMPLOYEE","priceAmount":75.5,"currency":"INR",
                 "billingPeriod":"MONTHLY","limits":{"maxEmployees":300},"modules":[%s]}"""
                .formatted(code, modules);
    }

    private ResultActions create(String token, String body) throws Exception {
        return mvc.perform(post("/api/v1/platform/plans")
                .header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions publish(String id) throws Exception {
        return mvc.perform(
                post("/api/v1/platform/plans/" + id + "/actions/publish").header("Authorization", OWNER));
    }

    @Test
    void seededPlansAreListedWithTheirEntitledModules() throws Exception {
        mvc.perform(get("/api/v1/platform/plans").header("Authorization", SUPPORT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].code", hasItems("TRIAL", "STARTER", "GROWTH", "ENTERPRISE")))
                .andExpect(jsonPath("$.data[?(@.code=='TRIAL')].trialDays").value(14))
                .andExpect(jsonPath(
                        "$.data[?(@.code=='GROWTH')].entitledModules[*]", hasItems("PAYROLL", "ORGANIZATION")));
    }

    @Test
    void createsDraftVersionsAndPublishingRetiresThePreviousVersion() throws Exception {
        String code = uniqueCode();
        JsonNode v1 = json.readTree(create(OWNER, plan(code, "\"CORE_HR\",\"LEAVE\""))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.data.status").value("DRAFT"))
                        .andExpect(jsonPath("$.data.version").value(1))
                        .andExpect(jsonPath("$.data.price.amount").value("75.50"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .path("data");
        publish(v1.path("id").asText())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
        publish(v1.path("id").asText())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PLAN_NOT_PUBLISHABLE"));

        JsonNode v2 = json.readTree(create(OWNER, plan(code, "\"CORE_HR\",\"LEAVE\",\"ATTENDANCE\""))
                        .andExpect(jsonPath("$.data.version").value(2))
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .path("data");
        publish(v2.path("id").asText()).andExpect(status().isOk());

        mvc.perform(get("/api/v1/platform/plans/" + v1.path("id").asText()).header("Authorization", OWNER))
                .andExpect(jsonPath("$.data.status").value("RETIRED"));
    }

    @Test
    void newTenantsGetTheLatestPublishedVersion() throws Exception {
        String code = uniqueCode();
        JsonNode p = json.readTree(create(OWNER, plan(code, "\"CORE_HR\""))
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .path("data");
        String tenantBody =
                """
                {"code":"%s","name":"Beta","planCode":"%s","primaryAdmin":{"email":"b@beta.in","name":"B"}}"""
                        .formatted(
                                "t"
                                        + UUID.randomUUID()
                                                .toString()
                                                .replace("-", "")
                                                .substring(0, 10),
                                code);

        mvc.perform(post("/api/v1/platform/tenants")
                        .header("Authorization", OWNER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenantBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("PLAN_NOT_AVAILABLE"));
        publish(p.path("id").asText()).andExpect(status().isOk());
        mvc.perform(post("/api/v1/platform/tenants")
                        .header("Authorization", OWNER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenantBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.subscription.planCode").value(code))
                .andExpect(jsonPath("$.data.subscription.price.amount").value("75.50"));
    }

    @Test
    void modulesMustBeCompleteKnownAndAssignable() throws Exception {
        create(OWNER, plan(uniqueCode(), "\"PAYROLL\",\"COMPLIANCE\""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("MISSING_MODULE_DEPENDENCIES"))
                .andExpect(jsonPath("$.error.details.length()").value(2));
        create(OWNER, plan(uniqueCode(), "\"PLATFORM\""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("MODULE_NOT_ASSIGNABLE"));
        create(OWNER, plan(uniqueCode(), "\"TIME_TRAVEL\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].code").value("UNKNOWN_MODULE"));
    }

    @Test
    void invalidPlansAre400() throws Exception {
        create(
                        OWNER,
                        """
                        {"code":"bad code","name":"","pricingModel":"FREE","priceAmount":-1,"currency":"rupees",
                         "billingPeriod":"WEEKLY","trialDays":500,"limits":{"maxEmployees":0},"modules":[]}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(
                        result -> assertThat(json.readTree(result.getResponse().getContentAsString())
                                        .path("error")
                                        .path("details")
                                        .size())
                                .isGreaterThanOrEqualTo(9));
    }

    @Test
    void onlyPlanConfiguratorsCanCreateOrPublish() throws Exception {
        create(SUPPORT, plan(uniqueCode(), "\"CORE_HR\"")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/platform/plans/" + UUID.randomUUID() + "/actions/publish")
                        .header("Authorization", SUPPORT))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/platform/plans/" + UUID.randomUUID() + "/actions/publish")
                        .header("Authorization", OWNER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PLAN_NOT_FOUND"));
    }
}
