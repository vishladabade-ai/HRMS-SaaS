package com.hrms.platform.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hrms.common.test.db.HrmsIntegrationTest;
import com.hrms.common.test.security.TestJwt;
import com.hrms.common.test.security.TestJwtConfiguration;
import com.hrms.platform.catalog.domain.DependencyGraph;
import com.hrms.platform.catalog.domain.Module;
import com.hrms.platform.catalog.domain.ModuleRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Runs the real Flyway migrations on MySQL (hrms_platform_test) and exercises the catalog API as a
 * platform admin (every request carries that token; see {@link ModuleCatalogSecurityTest} for 401/403).
 */
@HrmsIntegrationTest(properties = "hrms.test.database=hrms_platform_test")
@AutoConfigureMockMvc
@Import({TestJwtConfiguration.class, ModuleCatalogApiTest.PlatformAdminRequests.class})
class ModuleCatalogApiTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class PlatformAdminRequests {
        @Bean
        MockMvcBuilderCustomizer platformAdminToken() {
            String token =
                    TestJwt.platformUser().perms("platform.plan.configure").bearer();
            return builder -> builder.defaultRequest(get("/").header("Authorization", token));
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ModuleRepository modules;

    @Test
    void seedDataIsConsistent() {
        List<Module> all = modules.findAll();

        assertThat(all).hasSize(40);
        assertThat(all)
                .extracting(Module::getNumber)
                .containsExactlyInAnyOrderElementsOf(
                        java.util.stream.IntStream.rangeClosed(1, 40).boxed().toList());
        DependencyGraph graph = DependencyGraph.of(all); // throws on cycles or unknown references
        assertThat(graph.alwaysIncluded())
                .containsExactlyInAnyOrder(
                        "ORGANIZATION", "ACCESS", "NOTIFICATIONS", "SYSTEM_CONFIG", "SECURITY_AUDIT");
        assertThat(graph.isAssignable("PLATFORM")).isFalse();
    }

    @Test
    void listsAllModulesInCatalogOrder() throws Exception {
        mvc.perform(get("/api/v1/platform/modules").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(40))
                .andExpect(jsonPath("$.data[0].code").value("PLATFORM"))
                .andExpect(jsonPath("$.data[39].code").value("SECURITY_AUDIT"));
    }

    @Test
    void filtersByCategoryAndRelease() throws Exception {
        mvc.perform(get("/api/v1/platform/modules")
                        .param("filter", "category:eq:pay")
                        .param("filter", "plannedRelease:in:R1,R4")
                        .param("sort", "number,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(
                        "$.data[*].code", contains("EXPENSES", "LOANS", "BENEFITS", "COMPENSATION", "PAYROLL")))
                .andExpect(jsonPath("$.data[*].category", everyItem(is("PAY"))));
    }

    @Test
    void pagesThroughCatalog() throws Exception {
        mvc.perform(get("/api/v1/platform/modules").param("page", "3").param("size", "10"))
                .andExpect(jsonPath("$.data.length()").value(10))
                .andExpect(jsonPath("$.data[0].number").value(31))
                .andExpect(jsonPath("$.meta.totalPages").value(4));
    }

    @Test
    void rejectsUnsupportedFilters() throws Exception {
        mvc.perform(get("/api/v1/platform/modules").param("filter", "name:eq:x"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].code").value("NOT_FILTERABLE"));
        mvc.perform(get("/api/v1/platform/modules").param("filter", "category:like:PA"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].code").value("UNSUPPORTED_OPERATOR"));
    }

    @Test
    void getsOneModuleWithTransitiveDependencies() throws Exception {
        mvc.perform(get("/api/v1/platform/modules/COMPLIANCE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Compliance & Statutory Management"))
                .andExpect(jsonPath("$.data.dependsOn", contains("PAYROLL")))
                .andExpect(jsonPath("$.data.requiresAll", contains("CORE_HR", "ORGANIZATION", "PAYROLL")));
    }

    @Test
    void unknownModuleIs404() throws Exception {
        mvc.perform(get("/api/v1/platform/modules/TIME_TRAVEL"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MODULE_NOT_FOUND"));
    }

    @Test
    void dependencyCheckReportsWhatIsMissing() throws Exception {
        mvc.perform(post("/api/v1/platform/modules/dependency-check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modules\":[\"COMPLIANCE\",\"SCHEDULING\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(false))
                .andExpect(jsonPath("$.data.missing.COMPLIANCE", contains("CORE_HR", "PAYROLL")))
                .andExpect(jsonPath("$.data.missing.SCHEDULING", contains("ATTENDANCE", "CORE_HR")));
    }

    @Test
    void dependencyCheckPassesForCompleteSelection() throws Exception {
        mvc.perform(post("/api/v1/platform/modules/dependency-check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modules\":[\"CORE_HR\",\"ATTENDANCE\",\"LEAVE\",\"PAYROLL\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.missing").isEmpty())
                .andExpect(jsonPath(
                        "$.data.completeSet",
                        containsInAnyOrder(
                                "ACCESS",
                                "ATTENDANCE",
                                "CORE_HR",
                                "LEAVE",
                                "NOTIFICATIONS",
                                "ORGANIZATION",
                                "PAYROLL",
                                "SECURITY_AUDIT",
                                "SYSTEM_CONFIG")));
    }

    @Test
    void dependencyCheckRejectsUnknownAndPlatformModules() throws Exception {
        mvc.perform(post("/api/v1/platform/modules/dependency-check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modules\":[\"PAYROLL\",\"GHOST\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].code").value("UNKNOWN_MODULE"));
        mvc.perform(post("/api/v1/platform/modules/dependency-check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modules\":[\"PLATFORM\"]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("MODULE_NOT_ASSIGNABLE"));
        mvc.perform(post("/api/v1/platform/modules/dependency-check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modules\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }

    @Test
    void platformApisDoNotNeedATenant() throws Exception {
        mvc.perform(get("/api/v1/platform/modules/PAYROLL")).andExpect(status().isOk());
    }
}
