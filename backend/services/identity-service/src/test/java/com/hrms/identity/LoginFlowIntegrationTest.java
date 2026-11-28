package com.hrms.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrms.common.test.db.HrmsIntegrationTest;
import com.hrms.identity.account.application.BootstrapService;
import com.hrms.identity.account.domain.UserAccountRepository;
import com.hrms.identity.account.domain.UserType;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

/** The real browser login: authorization code + PKCE, end to end, on MySQL. */
@HrmsIntegrationTest(
        properties = {
            "hrms.test.database=hrms_identity_test",
            "hrms.events.dispatcher-enabled=false",
        })
@AutoConfigureMockMvc
class LoginFlowIntegrationTest {

    static final String CLIENT = "hrms-web";
    static final String REDIRECT = "http://localhost:5173/auth/callback";
    static final String TENANT_ADMIN = "admin@acme.local";
    static final String TENANT_PASSWORD = "Admin@12345";
    static final String OWNER = "owner@hrms.local";
    static final String OWNER_PASSWORD = "Owner@12345";
    static final UUID DEMO_TENANT = UUID.fromString("0193f2c4-0000-7000-8000-00000000000a");

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        registry.add("hrms.identity.signing-key.private-key-location", TestSigningKeys::privateLocation);
        registry.add("hrms.identity.signing-key.public-key-location", TestSigningKeys::publicLocation);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private BootstrapService bootstrap;

    @Autowired
    private UserAccountRepository users;

    record Tokens(String accessToken, String idToken, MockHttpSession session) {}

    /** Runs the whole browser flow and returns the issued tokens. */
    private Tokens logIn(String email, String password) throws Exception {
        String verifier = randomUrlSafe(48);
        String challenge = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(
                        MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        MockHttpSession session = new MockHttpSession();
        // A real query string, encoded once: the authorization endpoint reads parameters from it
        java.net.URI authorize = UriComponentsBuilder.fromPath("/oauth2/authorize")
                .queryParam("response_type", "code")
                .queryParam("client_id", CLIENT)
                .queryParam("redirect_uri", REDIRECT)
                .queryParam("scope", "openid profile")
                .queryParam("state", "st4te")
                .queryParam("code_challenge", challenge)
                .queryParam("code_challenge_method", "S256")
                .encode()
                .build()
                .toUri();
        MvcResult toLogin = mvc.perform(get(authorize).session(session).accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertThat(toLogin.getResponse().getRedirectedUrl()).endsWith("/login");

        MvcResult loggedIn = mvc.perform(post("/login")
                        .session(session)
                        .param("username", email)
                        .param("password", password)
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String back = loggedIn.getResponse().getRedirectedUrl();
        assertThat(back).as("back to the authorization request").contains("/oauth2/authorize");

        // URI, not String: the saved URL is already encoded and must not be encoded again
        MvcResult withCode = mvc.perform(
                        get(java.net.URI.create(back)).session(session).accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        var callback = UriComponentsBuilder.fromUriString(withCode.getResponse().getRedirectedUrl())
                .build();
        assertThat(callback.toUriString()).startsWith(REDIRECT);
        assertThat(callback.getQueryParams().getFirst("state")).isEqualTo("st4te");
        String code = URLDecoder.decode(callback.getQueryParams().getFirst("code"), StandardCharsets.UTF_8);

        MvcResult token = mvc.perform(post("/oauth2/token")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("grant_type", "authorization_code")
                        .param("code", code)
                        .param("redirect_uri", REDIRECT)
                        .param("client_id", CLIENT)
                        .param("code_verifier", verifier))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = json.readTree(token.getResponse().getContentAsString());
        assertThat(body.path("token_type").asText()).isEqualTo("Bearer");
        return new Tokens(
                body.path("access_token").asText(), body.path("id_token").asText(), session);
    }

    private MvcResult attemptLogin(String email, String password) throws Exception {
        return mvc.perform(post("/login")
                        .session(new MockHttpSession())
                        .param("username", email)
                        .param("password", password)
                        .with(csrf()))
                .andReturn();
    }

    @Test
    void tenantAdminLogsInWithPkceAndGetsAdr0009Claims() throws Exception {
        Tokens tokens = logIn(TENANT_ADMIN, TENANT_PASSWORD);

        Jwt access = jwtDecoder.decode(tokens.accessToken());
        UUID userId = UUID.fromString(access.getSubject());
        assertThat(users.findById(userId)).get().satisfies(u -> assertThat(u.getEmail())
                .isEqualTo(TENANT_ADMIN));
        assertThat(access.getIssuer().toString()).isEqualTo("http://localhost:8083");
        assertThat(access.getClaimAsString("user_type")).isEqualTo("TENANT");
        assertThat(access.getClaimAsString("tenant_id")).isEqualTo(DEMO_TENANT.toString());
        assertThat(access.getClaimAsStringList("roles")).contains("ORG_ADMIN", "SUPER_HR_ADMIN");
        List<String> perms = access.getClaimAsStringList("perms");
        assertThat(perms).contains("org.structure.create", "corehr.employee.view", "access.role.assign");
        assertThat(perms).noneMatch(p -> p.startsWith("platform."));
        assertThat(access.getExpiresAt()).isBefore(access.getIssuedAt().plusSeconds(15 * 60 + 1));

        Jwt id = jwtDecoder.decode(tokens.idToken());
        assertThat(id.getClaimAsString("email")).isEqualTo(TENANT_ADMIN);
        assertThat(users.findById(userId).orElseThrow().getLastLoginAt()).isNotNull();
    }

    @Test
    void platformOwnerTokenHasNoTenant() throws Exception {
        Jwt access = jwtDecoder.decode(logIn(OWNER, OWNER_PASSWORD).accessToken());

        assertThat(access.getClaimAsString("user_type")).isEqualTo("PLATFORM");
        assertThat(access.getClaims()).doesNotContainKey("tenant_id");
        assertThat(access.getClaimAsStringList("perms")).contains("platform.plan.configure", "platform.tenant.create");
    }

    @Test
    void issuedTokenWorksOnTheApi() throws Exception {
        String token = logIn(TENANT_ADMIN, TENANT_PASSWORD).accessToken();

        mvc.perform(get("/api/v1/identity/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(TENANT_ADMIN))
                .andExpect(jsonPath("$.data.tenantId").value(DEMO_TENANT.toString()))
                .andExpect(jsonPath("$.data.roles").isArray());
        mvc.perform(get("/api/v1/identity/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    void signOutEndsTheIdentitySessionAndReturnsToTheApp() throws Exception {
        Tokens tokens = logIn(OWNER, OWNER_PASSWORD);
        java.net.URI logout = UriComponentsBuilder.fromPath("/connect/logout")
                .queryParam("client_id", CLIENT)
                .queryParam("id_token_hint", tokens.idToken())
                .queryParam("post_logout_redirect_uri", "http://localhost:5173/")
                .encode()
                .build()
                .toUri();

        MvcResult result = mvc.perform(get(logout).session(tokens.session()))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("http://localhost:5173/");
        assertThat(tokens.session().isInvalid()).as("identity session ended").isTrue();
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
        assertThat(attemptLogin(TENANT_ADMIN, "wrong-password").getResponse().getRedirectedUrl())
                .isEqualTo("/login?error");
        assertThat(attemptLogin("nobody@nowhere.example", "whatever")
                        .getResponse()
                        .getRedirectedUrl())
                .isEqualTo("/login?error");
    }

    @Test
    void fiveWrongPasswordsLockTheAccount() throws Exception {
        UUID tenant = UUID.randomUUID();
        String email = "lockme-" + tenant + "@acme.local";
        bootstrap.ensureTenantAdmin(tenant, email, "Lock Me", "Correct@12345");

        for (int i = 0; i < 5; i++) {
            attemptLogin(email, "wrong-" + i);
        }
        assertThat(attemptLogin(email, "Correct@12345").getResponse().getRedirectedUrl())
                .as("correct password refused while locked")
                .isEqualTo("/login?error");
        assertThat(users.findByEmail(email).orElseThrow().getLockedUntil()).isNotNull();
    }

    @Test
    void publishesDiscoveryAndPublicKeysOnly() throws Exception {
        mvc.perform(get("/.well-known/openid-configuration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issuer").value("http://localhost:8083"))
                .andExpect(jsonPath("$.code_challenge_methods_supported[0]").value("S256"));
        mvc.perform(get("/oauth2/jwks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].kid").isNotEmpty())
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }

    @Test
    void pkceIsRequired() throws Exception {
        mvc.perform(get("/oauth2/authorize?response_type=code&client_id=" + CLIENT + "&redirect_uri=" + REDIRECT
                                + "&scope=openid&state=x")
                        .accept(MediaType.TEXT_HTML))
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl())
                        .as("error back to the app, not a login")
                        .contains("error=invalid_request"));
    }

    @Test
    void bootstrapIsIdempotent() {
        long before = users.count();

        bootstrap.ensurePlatform(OWNER, "Product Owner", OWNER_PASSWORD);
        bootstrap.ensureTenantAdmin(DEMO_TENANT, TENANT_ADMIN, "Acme Admin", TENANT_PASSWORD);

        assertThat(users.count()).isEqualTo(before);
        assertThat(users.existsByUserType(UserType.PLATFORM)).isTrue();
    }

    private static String randomUrlSafe(int bytes) {
        byte[] b = new byte[bytes];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
