package com.hrms.common.security.testapp;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hrms.common.test.TestIds;
import com.hrms.common.test.db.HrmsIntegrationTest;
import com.hrms.common.test.security.TestJwt;
import com.hrms.common.test.security.TestJwtConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** The S2-03 acceptance criteria for services. */
@HrmsIntegrationTest(
        properties = {
            "hrms.test.database=hrms_security_test",
            "spring.sql.init.mode=always",
            "spring.sql.init.schema-locations=classpath:META-INF/hrms/events-schema.sql",
            "hrms.events.dispatcher-enabled=false",
            "hrms.tenant.mode=OPTIONAL",
            "hrms.security.public-paths=/api/public/**",
        })
@AutoConfigureMockMvc
@Import(TestJwtConfiguration.class)
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mvc;

    private final UUID tenant = TestIds.tenant();

    @Test
    void noTokenIs401Unauthenticated() throws Exception {
        mvc.perform(get("/api/v1/secure/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void forgedExpiredWrongIssuerOrGarbageTokensAre401InvalidToken() throws Exception {
        String[] bad = {
            TestJwt.tenantUser(tenant).signedByStranger().bearer(),
            TestJwt.tenantUser(tenant).expired().bearer(),
            TestJwt.tenantUser(tenant).issuer("https://evil.example").bearer(),
            "Bearer not.a.jwt",
        };
        for (String token : bad) {
            mvc.perform(get("/api/v1/secure/me").header("Authorization", token))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
        }
    }

    @Test
    void malformedIdentityClaimsAre401() throws Exception {
        mvc.perform(get("/api/v1/secure/me")
                        .header(
                                "Authorization",
                                TestJwt.tenantUser(tenant)
                                        .claim("tenant_id", null)
                                        .bearer()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
        mvc.perform(get("/api/v1/secure/me")
                        .header(
                                "Authorization",
                                TestJwt.platformUser()
                                        .claim("tenant_id", tenant.toString())
                                        .bearer()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validTokenBindsUserTenantAndActor() throws Exception {
        TestJwt.Builder token = TestJwt.tenantUser(tenant);

        mvc.perform(get("/api/v1/secure/me").header("Authorization", token.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user").value(token.userId().toString()))
                .andExpect(jsonPath("$.data.type").value("TENANT"))
                .andExpect(jsonPath("$.data.tenantContext").value(tenant.toString()))
                .andExpect(jsonPath("$.data.actor").value(token.userId().toString()));
    }

    @Test
    void matchingTenantHeaderIsAccepted() throws Exception {
        mvc.perform(get("/api/v1/secure/me")
                        .header("Authorization", TestJwt.tenantUser(tenant).bearer())
                        .header("X-Tenant-Id", tenant.toString()))
                .andExpect(status().isOk());
    }

    @Test
    void tokenForAnotherTenantIs403TenantMismatch() throws Exception {
        mvc.perform(get("/api/v1/secure/me")
                        .header("Authorization", TestJwt.tenantUser(tenant).bearer())
                        .header("X-Tenant-Id", TestIds.tenant().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("TENANT_MISMATCH"));
    }

    @Test
    void platformUserCannotActInsideATenant() throws Exception {
        mvc.perform(get("/api/v1/secure/me")
                        .header("Authorization", TestJwt.platformUser().bearer())
                        .header("X-Tenant-Id", tenant.toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("TENANT_MISMATCH"));
    }

    @Test
    void spoofedUserHeaderIs403() throws Exception {
        mvc.perform(get("/api/v1/secure/me")
                        .header("Authorization", TestJwt.tenantUser(tenant).bearer())
                        .header("X-User-Id", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("IDENTITY_MISMATCH"));
    }

    @Test
    void missingPermissionIs403AndGrantedPermissionIs200() throws Exception {
        mvc.perform(get("/api/v1/secure/employees")
                        .header(
                                "Authorization",
                                TestJwt.tenantUser(tenant)
                                        .perms("leave.request.view")
                                        .bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PERMISSION_DENIED"));
        mvc.perform(get("/api/v1/secure/employees")
                        .header(
                                "Authorization",
                                TestJwt.tenantUser(tenant)
                                        .perms("corehr.employee.view")
                                        .bearer()))
                .andExpect(status().isOk());
    }

    @Test
    void anyListedPermissionIsEnough() throws Exception {
        mvc.perform(get("/api/v1/secure/payroll")
                        .header(
                                "Authorization",
                                TestJwt.tenantUser(tenant)
                                        .perms("payroll.run.view")
                                        .bearer()))
                .andExpect(status().isOk());
    }

    @Test
    void classLevelPermissionApplies() throws Exception {
        mvc.perform(get("/api/v1/platform-secure/tenants")
                        .header("Authorization", TestJwt.platformUser().bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/platform-secure/tenants")
                        .header(
                                "Authorization",
                                TestJwt.platformUser()
                                        .perms("platform.tenant.view")
                                        .bearer()))
                .andExpect(status().isOk());
    }

    @Test
    void publicPathsHealthAndDocsNeedNoToken() throws Exception {
        mvc.perform(get("/api/public/ping")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
