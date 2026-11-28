package com.hrms.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hrms.common.events.http.EventSignature;
import com.hrms.common.events.outbox.OutboxDispatcher;
import com.hrms.common.test.db.HrmsIntegrationTest;
import com.hrms.common.web.id.UuidV7;
import com.hrms.identity.account.application.BootstrapService;
import com.hrms.identity.account.domain.RoleRepository;
import com.hrms.identity.account.domain.UserAccountRepository;
import com.hrms.identity.account.domain.UserStatus;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** platform-service → identity-service over HTTP push: provisioning and suspension. */
@HrmsIntegrationTest(properties = {"hrms.test.database=hrms_identity_test", "hrms.events.dispatcher-enabled=false"})
@AutoConfigureMockMvc
class TenantEventsIntegrationTest {

    static final String SECRET = "local-dev-platform-events-secret";

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        registry.add("hrms.identity.signing-key.private-key-location", TestSigningKeys::privateLocation);
        registry.add("hrms.identity.signing-key.public-key-location", TestSigningKeys::publicLocation);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private OutboxDispatcher dispatcher;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private RoleRepository roles;

    @Autowired
    private BootstrapService bootstrap;

    private ResultActions push(String type, UUID tenant, String data) throws Exception {
        String body =
                """
                {"id":"%s","type":"%s","source":"platform-service","tenantId":"%s","subject":"tenant/%s",
                 "time":"%s","data":%s}"""
                        .formatted(UuidV7.generate(), type, tenant, tenant, Instant.now(), data);
        long ts = Instant.now().getEpochSecond();
        return mvc.perform(post("/internal/events")
                .contentType(MediaType.APPLICATION_JSON)
                .header(EventSignature.SOURCE_HEADER, "platform-service")
                .header(EventSignature.TIMESTAMP_HEADER, Long.toString(ts))
                .header(EventSignature.SIGNATURE_HEADER, EventSignature.sign(SECRET, ts, body))
                .content(body));
    }

    private void created(UUID tenant, String code, String email) throws Exception {
        push(
                        "platform.tenant.created.v1",
                        tenant,
                        """
                        {"tenantId":"%s","code":"%s","name":"X","status":"TRIAL","planCode":"TRIAL",
                         "primaryAdminEmail":"%s","primaryAdminName":"Meera Iyer"}"""
                                .formatted(tenant, code, email))
                .andExpect(status().isAccepted());
        drain();
    }

    private void statusChanged(UUID tenant, String to) throws Exception {
        push(
                        "platform.tenant.status-changed.v1",
                        tenant,
                        """
                        {"tenantId":"%s","code":"c","fromStatus":"TRIAL","toStatus":"%s","reason":"test"}"""
                                .formatted(tenant, to))
                .andExpect(status().isAccepted());
        drain();
    }

    private void drain() {
        while (dispatcher.dispatchOnce() > 0) {
            // deliver everything that is due
        }
    }

    private String loginResult(String email, String password) throws Exception {
        return mvc.perform(post("/login")
                        .session(new MockHttpSession())
                        .param("username", email)
                        .param("password", password)
                        .with(csrf()))
                .andReturn()
                .getResponse()
                .getRedirectedUrl();
    }

    @Test
    void newTenantGetsDefaultRolesAndAnInvitedAdmin() throws Exception {
        UUID tenant = UUID.randomUUID();
        String email = "admin-" + tenant + "@globex.in";

        created(tenant, "globex", email);

        var admin = users.findByEmail(email).orElseThrow();
        assertThat(admin.getTenantId()).isEqualTo(tenant);
        assertThat(admin.getStatus()).isEqualTo(UserStatus.INVITED);
        assertThat(admin.getPasswordHash()).isNull();
        assertThat(admin.roleCodes()).containsExactlyInAnyOrder("ORG_ADMIN", "SUPER_HR_ADMIN");
        assertThat(roles.findByTenantIdAndCode(tenant, "EMPLOYEE")).isPresent();
    }

    @Test
    void redeliveryChangesNothing() throws Exception {
        UUID tenant = UUID.randomUUID();
        String email = "again-" + tenant + "@globex.in";
        created(tenant, "globex", email);
        long before = users.count();

        created(tenant, "globex", email);

        assertThat(users.count()).isEqualTo(before);
    }

    @Test
    void emailAlreadyUsedElsewhereIsNotHijacked() throws Exception {
        UUID tenant = UUID.randomUUID();

        created(tenant, "other", "admin@acme.local"); // belongs to the demo tenant

        assertThat(users.findByEmail("admin@acme.local").orElseThrow().getTenantId())
                .as("still the original tenant's user")
                .isNotEqualTo(tenant);
        assertThat(roles.findByTenantIdAndCode(tenant, "ORG_ADMIN"))
                .as("roles still created")
                .isPresent();
    }

    @Test
    void suspendedTenantsUsersCannotLogInUntilReactivated() throws Exception {
        UUID tenant = UUID.randomUUID();
        String email = "user-" + tenant + "@globex.in";
        bootstrap.ensureTenantAdmin(tenant, email, "Active User", "Active@12345");
        assertThat(loginResult(email, "Active@12345")).doesNotContain("error");

        statusChanged(tenant, "SUSPENDED");
        assertThat(loginResult(email, "Active@12345")).isEqualTo("/login?error");

        statusChanged(tenant, "ACTIVE");
        assertThat(loginResult(email, "Active@12345")).doesNotContain("error");
    }

    @Test
    void unsignedPushesAreRejectedAndUserTokensAreNotNeeded() throws Exception {
        mvc.perform(post("/internal/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
