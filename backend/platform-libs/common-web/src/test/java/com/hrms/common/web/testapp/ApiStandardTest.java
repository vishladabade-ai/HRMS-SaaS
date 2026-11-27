package com.hrms.common.web.testapp;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies the ADR 0004 response contract end to end through the auto-configuration. */
@SpringBootTest
@AutoConfigureMockMvc
class ApiStandardTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void successEnvelopeWithMoneyAsString() throws Exception {
        mvc.perform(get("/api/v1/samples/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Priya"))
                .andExpect(jsonPath("$.data.salary.amount").value("125000.50"))
                .andExpect(jsonPath("$.data.salary.currency").value("INR"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.meta").doesNotExist());
    }

    @Test
    void correlationIdIsEchoedAndUsedAsTraceId() throws Exception {
        mvc.perform(get("/api/v1/samples/1").header("X-Correlation-Id", "abc12345-from-gateway"))
                .andExpect(header().string("X-Correlation-Id", "abc12345-from-gateway"))
                .andExpect(jsonPath("$.traceId").value("abc12345-from-gateway"));
    }

    @Test
    void unsafeCorrelationIdIsReplaced() throws Exception {
        mvc.perform(get("/api/v1/samples/1").header("X-Correlation-Id", "<script>"))
                .andExpect(header().string("X-Correlation-Id", not(containsString("<"))));
    }

    @Test
    void listEnvelopeWithMetaAndDefaultSort() throws Exception {
        mvc.perform(get("/api/v1/samples").param("filter", "status:eq:ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0]").value("name|1"))
                .andExpect(jsonPath("$.meta.size").value(20));
    }

    @Test
    void invalidQueryIs400WithDetails() throws Exception {
        mvc.perform(get("/api/v1/samples").param("sort", "salary"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_QUERY"))
                .andExpect(jsonPath("$.error.details[0].code").value("NOT_SORTABLE"));
    }

    @Test
    void notFoundIs404WithEntityCode() throws Exception {
        mvc.perform(get("/api/v1/samples/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("EMPLOYEE_NOT_FOUND"));
    }

    @Test
    void bodyValidationIs400WithFieldDetails() throws Exception {
        mvc.perform(post("/api/v1/samples")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details.length()").value(2))
                .andExpect(jsonPath("$.error.details[?(@.field=='name')].code").value("NOT_BLANK"))
                .andExpect(jsonPath("$.error.details[?(@.field=='email')].code").value("EMAIL"));
    }

    @Test
    void paramValidationIs400() throws Exception {
        mvc.perform(get("/api/v1/samples/limited").param("count", "11"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details[0].field").value("count"));
    }

    @Test
    void malformedBodyIs400() throws Exception {
        mvc.perform(post("/api/v1/samples")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{oops"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void businessRuleIs422() throws Exception {
        mvc.perform(get("/api/v1/samples/rule"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("LEAVE_BALANCE_INSUFFICIENT"));
    }

    @Test
    void optimisticLockIs409VersionConflict() throws Exception {
        mvc.perform(get("/api/v1/samples/stale"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
    }

    @Test
    void integrityViolationIs409WithoutLeakingSql() throws Exception {
        mvc.perform(get("/api/v1/samples/duplicate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DATA_CONFLICT"))
                .andExpect(content().string(not(containsString("ux_employee_email"))));
    }

    @Test
    void unexpectedErrorIs500WithoutInternals() throws Exception {
        mvc.perform(get("/api/v1/samples/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("secret internal detail"))));
    }

    @Test
    void unknownPathIs404AndWrongMethodIs405() throws Exception {
        mvc.perform(get("/api/v1/nothing-here"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        mvc.perform(post("/api/v1/samples/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
    }
}
