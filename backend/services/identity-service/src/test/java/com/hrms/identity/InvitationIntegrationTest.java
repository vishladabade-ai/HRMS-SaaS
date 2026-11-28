package com.hrms.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrms.common.test.db.HrmsIntegrationTest;
import com.hrms.identity.account.application.InvitationSender;
import com.hrms.identity.account.application.TenantProvisioningService;
import com.hrms.identity.account.domain.UserAccountRepository;
import com.hrms.identity.account.domain.UserStatus;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

/** Invite → set password → signed in, plus every way a link must fail (FRD 03). */
@HrmsIntegrationTest(properties = {"hrms.test.database=hrms_identity_test", "hrms.events.dispatcher-enabled=false"})
@AutoConfigureMockMvc
@Import(InvitationIntegrationTest.RecordingSender.class)
class InvitationIntegrationTest {

    static final String GOOD_PASSWORD = "Harbour-Lights-42";

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        registry.add("hrms.identity.signing-key.private-key-location", TestSigningKeys::privateLocation);
        registry.add("hrms.identity.signing-key.public-key-location", TestSigningKeys::publicLocation);
    }

    /** Captures links instead of emailing them. */
    @TestConfiguration
    static class RecordingSender {
        static final List<Sent> SENT = Collections.synchronizedList(new ArrayList<>());

        record Sent(String email, URI link, boolean firstAdmin) {}

        @Bean
        @Primary
        InvitationSender recordingInvitationSender() {
            return (invitee, link, expiresAt) -> SENT.add(new Sent(invitee.email(), link, invitee.firstAdminOfTenant()));
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TenantProvisioningService provisioning;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private JWKSource<SecurityContext> jwkSource;

    @Autowired
    private ObjectMapper json;

    @BeforeEach
    void clear() {
        RecordingSender.SENT.clear();
    }

    /** A tenant whose primary admin was just invited; returns the token from the emailed link. */
    private String newTenantAdmin(UUID tenant, String email) {
        provisioning.tenantCreated(tenant, "t" + tenant.toString().substring(0, 8), "ACTIVE", email, "Meera Iyer");
        var sent = RecordingSender.SENT.stream().filter(s -> s.email().equals(email)).reduce((a, b) -> b).orElseThrow();
        assertThat(sent.firstAdmin()).isTrue();
        return tokenOf(sent.link());
    }

    private static String tokenOf(URI link) {
        assertThat(link.toString()).startsWith("http://localhost:8083/invite?token=");
        return UriComponentsBuilder.fromUri(link).build().getQueryParams().getFirst("token");
    }

    private MvcResult submit(String token, String password, String confirm, MockHttpSession session) throws Exception {
        return mvc.perform(post("/invite")
                        .session(session)
                        .param("token", token)
                        .param("password", password)
                        .param("confirmPassword", confirm)
                        .with(csrf()))
                .andReturn();
    }

    private String bearer(UUID userId, String userType, UUID tenantId, String... perms) {
        var claims = JwtClaimsSet.builder()
                .issuer("http://localhost:8083")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("user_type", userType)
                .claim("name", "Test")
                .claim("roles", List.of())
                .claim("perms", List.of(perms));
        if (tenantId != null) {
            claims.claim("tenant_id", tenantId.toString());
        }
        String jwt = new NimbusJwtEncoder(jwkSource)
                .encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims.build()))
                .getTokenValue();
        return "Bearer " + jwt;
    }

    @Test
    void invitedAdminSetsPasswordAndIsSignedInStraightAway() throws Exception {
        UUID tenant = UUID.randomUUID();
        String email = "meera-" + tenant + "@umbrella.in";
        String token = newTenantAdmin(tenant, email);

        mvc.perform(get("/invite").param("token", token))
                .andExpect(status().isOk())
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Welcome, <span>Meera Iyer</span>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(email)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"_csrf\"")));

        MockHttpSession session = new MockHttpSession();
        MvcResult done = submit(token, GOOD_PASSWORD, GOOD_PASSWORD, session);

        assertThat(done.getResponse().getRedirectedUrl()).isEqualTo("http://localhost:5173/?welcome=1");
        var user = users.findByEmail(email).orElseThrow();
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.getPasswordHash()).startsWith("{bcrypt}").doesNotContain(GOOD_PASSWORD);

        // The app's sign-in now completes without the password: the session is authenticated.
        String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(new SecureRandom().generateSeed(32));
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        URI authorize = UriComponentsBuilder.fromPath("/oauth2/authorize")
                .queryParam("response_type", "code")
                .queryParam("client_id", "hrms-web")
                .queryParam("redirect_uri", "http://localhost:5173/auth/callback")
                .queryParam("scope", "openid profile")
                .queryParam("state", "s")
                .queryParam("code_challenge", challenge)
                .queryParam("code_challenge_method", "S256")
                .encode()
                .build()
                .toUri();
        String redirect = mvc.perform(get(authorize).session(session).accept(MediaType.TEXT_HTML))
                .andReturn()
                .getResponse()
                .getRedirectedUrl();
        assertThat(redirect).startsWith("http://localhost:5173/auth/callback?code=");

        // And the password works on the normal login form.
        String login = mvc.perform(post("/login")
                        .session(new MockHttpSession())
                        .param("username", email)
                        .param("password", GOOD_PASSWORD)
                        .with(csrf()))
                .andReturn()
                .getResponse()
                .getRedirectedUrl();
        assertThat(login).doesNotContain("error");
    }

    @Test
    void aLinkWorksOnlyOnce() throws Exception {
        UUID tenant = UUID.randomUUID();
        String token = newTenantAdmin(tenant, "once-" + tenant + "@umbrella.in");
        submit(token, GOOD_PASSWORD, GOOD_PASSWORD, new MockHttpSession());

        mvc.perform(get("/invite").param("token", token))
                .andExpect(status().isGone())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("can no longer be used")));
        assertThat(submit(token, "Another-Pass-99", "Another-Pass-99", new MockHttpSession())
                        .getResponse()
                        .getStatus())
                .isEqualTo(410);
    }

    @Test
    void unknownMissingOrMalformedTokensAllLookTheSame() throws Exception {
        for (String token : new String[] {"x".repeat(43), "short", ""}) {
            mvc.perform(get("/invite").param("token", token)).andExpect(status().isGone());
        }
        mvc.perform(get("/invite")).andExpect(status().isGone());
    }

    @Test
    void weakOrMismatchedPasswordsAreExplainedAndTheLinkStaysValid() throws Exception {
        UUID tenant = UUID.randomUUID();
        String email = "weak-" + tenant + "@umbrella.in";
        String token = newTenantAdmin(tenant, email);

        MvcResult weak = submit(token, "short1", "short1", new MockHttpSession());
        assertThat(weak.getResponse().getStatus()).isEqualTo(422);
        assertThat(weak.getResponse().getContentAsString()).contains("Use at least 10 characters.");

        MvcResult personal = submit(token, "meera-iyer-2026", "meera-iyer-2026", new MockHttpSession());
        assertThat(personal.getResponse().getContentAsString()).contains("Do not use your email address or name");

        MvcResult mismatch = submit(token, GOOD_PASSWORD, GOOD_PASSWORD + "x", new MockHttpSession());
        assertThat(mismatch.getResponse().getContentAsString()).contains("The two passwords do not match.");

        assertThat(users.findByEmail(email).orElseThrow().getStatus()).isEqualTo(UserStatus.INVITED);
        assertThat(submit(token, GOOD_PASSWORD, GOOD_PASSWORD, new MockHttpSession())
                        .getResponse()
                        .getRedirectedUrl())
                .contains("welcome=1");
    }

    @Test
    void theFormNeedsItsCsrfToken() throws Exception {
        UUID tenant = UUID.randomUUID();
        String token = newTenantAdmin(tenant, "csrf-" + tenant + "@umbrella.in");
        mvc.perform(post("/invite")
                        .param("token", token)
                        .param("password", GOOD_PASSWORD)
                        .param("confirmPassword", GOOD_PASSWORD))
                .andExpect(status().isForbidden());
    }

    @Test
    void resendReplacesTheOldLink() throws Exception {
        UUID tenant = UUID.randomUUID();
        String email = "resend-" + tenant + "@umbrella.in";
        String oldToken = newTenantAdmin(tenant, email);

        mvc.perform(post("/api/v1/identity/invitations")
                        .header("Authorization", bearer(UUID.randomUUID(), "PLATFORM", null, "platform.tenant.update"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("email", email.toUpperCase()))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.expiresAt").isNotEmpty());

        String newToken = tokenOf(RecordingSender.SENT.getLast().link());
        assertThat(newToken).isNotEqualTo(oldToken);
        mvc.perform(get("/invite").param("token", oldToken)).andExpect(status().isGone());
        mvc.perform(get("/invite").param("token", newToken)).andExpect(status().isOk());
    }

    @Test
    void tenantAdminsResendOnlyInsideTheirOwnTenant() throws Exception {
        UUID tenant = UUID.randomUUID();
        String email = "own-" + tenant + "@umbrella.in";
        newTenantAdmin(tenant, email);
        String body = json.writeValueAsString(java.util.Map.of("email", email));

        mvc.perform(post("/api/v1/identity/invitations")
                        .header("Authorization", bearer(UUID.randomUUID(), "TENANT", tenant, "access.user.create"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isAccepted());
        mvc.perform(post("/api/v1/identity/invitations")
                        .header("Authorization", bearer(UUID.randomUUID(), "TENANT", UUID.randomUUID(), "access.user.create"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("USER_NOT_FOUND"));
        mvc.perform(post("/api/v1/identity/invitations")
                        .header("Authorization", bearer(UUID.randomUUID(), "TENANT", tenant, "access.user.view"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void activeUsersAreNotReinvited() throws Exception {
        mvc.perform(post("/api/v1/identity/invitations")
                        .header("Authorization", bearer(UUID.randomUUID(), "PLATFORM", null, "platform.tenant.update"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@acme.local\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("USER_NOT_INVITED"));
    }
}
