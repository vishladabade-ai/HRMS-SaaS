package com.hrms.platform.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hrms.common.test.TestIds;
import com.hrms.common.test.db.HrmsIntegrationTest;
import com.hrms.common.test.security.TestJwt;
import com.hrms.common.test.security.TestJwtConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Only platform users holding platform.plan.configure may use the catalog. */
@HrmsIntegrationTest(properties = "hrms.test.database=hrms_platform_test")
@AutoConfigureMockMvc
@Import(TestJwtConfiguration.class)
class ModuleCatalogSecurityTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void noTokenIs401() throws Exception {
        mvc.perform(get("/api/v1/platform/modules"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    void platformUserWithoutPermissionIs403() throws Exception {
        mvc.perform(get("/api/v1/platform/modules")
                        .header(
                                "Authorization",
                                TestJwt.platformUser()
                                        .perms("platform.tenant.view")
                                        .bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PERMISSION_DENIED"));
    }

    @Test
    void tenantUserIs403EvenIfTheTokenWronglyCarriesAPlatformPermission() throws Exception {
        mvc.perform(post("/api/v1/platform/modules/dependency-check")
                        .header(
                                "Authorization",
                                TestJwt.tenantUser(TestIds.tenant())
                                        .perms("platform.plan.configure")
                                        .bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modules\":[\"PAYROLL\"]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PERMISSION_DENIED"));
    }

    @Test
    void healthIsOpen() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
