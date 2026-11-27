package com.hrms.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.ServerSocket;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/** S2-07 and S2-03 (edge) acceptance criteria, end to end through a real gateway and stub services. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "hrms.gateway.rate-limit.requests-per-window=1000")
class GatewayTest {

    static final StubService PLATFORM = new StubService("platform-service");
    static final StubService HELLO = new StubService("hello-service");
    static final int CLOSED_PORT = freePort();

    static final UUID USER = UUID.randomUUID();
    static final UUID TENANT = UUID.randomUUID();
    static final String TOKEN = GatewayTokens.tenantUser(USER, TENANT);

    @DynamicPropertySource
    static void routes(DynamicPropertyRegistry registry) {
        registry.add("hrms.gateway.jwt.public-key-location", GatewayTokens::publicKeyLocation);
        registry.add("hrms.gateway.routes.platform.path-prefix", () -> "/api/v1/platform");
        registry.add("hrms.gateway.routes.platform.uri", PLATFORM::url);
        registry.add("hrms.gateway.routes.hello.path-prefix", () -> "/api/v1/hello");
        registry.add("hrms.gateway.routes.hello.uri", HELLO::url);
        registry.add("hrms.gateway.routes.down.path-prefix", () -> "/api/v1/down");
        registry.add("hrms.gateway.routes.down.uri", () -> "http://127.0.0.1:" + CLOSED_PORT);
    }

    @AfterAll
    static void stopStubs() {
        PLATFORM.close();
        HELLO.close();
    }

    @Autowired
    private WebTestClient web;

    @Test
    void routesByPathPrefixKeepingTheFullPathAndToken() {
        web.get()
                .uri("/api/v1/platform/modules?filter=category:eq:PAY")
                .header(HttpHeaders.AUTHORIZATION, TOKEN)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.data.service")
                .isEqualTo("platform-service");
        assertThat(PLATFORM.lastPath()).isEqualTo("/api/v1/platform/modules?filter=category:eq:PAY");
        assertThat(PLATFORM.lastHeader("Authorization"))
                .as("services re-validate the token")
                .isEqualTo(TOKEN);
    }

    @Test
    void identityHeadersComeFromTheToken() {
        web.get()
                .uri("/api/v1/platform/modules")
                .header(HttpHeaders.AUTHORIZATION, TOKEN)
                .header("X-Tenant-Id", "spoofed-tenant")
                .header("X-User-Id", "spoofed-user")
                .exchange()
                .expectStatus()
                .isOk();

        assertThat(PLATFORM.lastHeader("X-Tenant-Id")).isEqualTo(TENANT.toString());
        assertThat(PLATFORM.lastHeader("X-User-Id")).isEqualTo(USER.toString());
    }

    @Test
    void platformUserGetsNoTenantHeader() {
        web.get()
                .uri("/api/v1/platform/modules")
                .header(HttpHeaders.AUTHORIZATION, GatewayTokens.platformUser(USER))
                .header("X-Tenant-Id", TENANT.toString())
                .exchange()
                .expectStatus()
                .isOk();

        assertThat(PLATFORM.lastHeader("X-Tenant-Id")).isNull();
        assertThat(PLATFORM.lastHeader("X-User-Id")).isEqualTo(USER.toString());
    }

    @Test
    void apiWithoutTokenIs401() {
        web.get()
                .uri("/api/v1/platform/modules")
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectHeader()
                .valueEquals("WWW-Authenticate", "Bearer")
                .expectBody()
                .jsonPath("$.error.code")
                .isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.traceId")
                .isNotEmpty();
    }

    @Test
    void forgedOrExpiredTokenIs401InvalidToken() {
        for (String bad :
                new String[] {GatewayTokens.forged(USER, TENANT), GatewayTokens.expired(USER, TENANT), "Bearer garbage"
                }) {
            web.get()
                    .uri("/api/v1/platform/modules")
                    .header(HttpHeaders.AUTHORIZATION, bad)
                    .exchange()
                    .expectStatus()
                    .isUnauthorized()
                    .expectBody()
                    .jsonPath("$.error.code")
                    .isEqualTo("INVALID_TOKEN");
        }
    }

    @Test
    void publicPathNeedsNoTokenAndCarriesNoIdentity() {
        web.get()
                .uri("/api/v1/hello")
                .header("X-User-Id", "spoofed")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.data.service")
                .isEqualTo("hello-service");
        assertThat(HELLO.lastHeader("X-User-Id")).isNull();
    }

    @Test
    void createsCorrelationIdAndForwardsIt() {
        String returned = web.get()
                .uri("/api/v1/hello")
                .exchange()
                .expectHeader()
                .exists("X-Correlation-Id")
                .returnResult(String.class)
                .getResponseHeaders()
                .getFirst("X-Correlation-Id");

        assertThat(HELLO.lastHeader("X-Correlation-Id")).isEqualTo(returned);
    }

    @Test
    void keepsSafeIncomingCorrelationIdAndReplacesUnsafeOne() {
        web.get()
                .uri("/api/v1/hello")
                .header("X-Correlation-Id", "abc12345-from-browser")
                .exchange()
                .expectHeader()
                .valueEquals("X-Correlation-Id", "abc12345-from-browser");
        assertThat(HELLO.lastHeader("X-Correlation-Id")).isEqualTo("abc12345-from-browser");

        web.get()
                .uri("/api/v1/hello")
                .header("X-Correlation-Id", "<script>alert(1)</script>")
                .exchange()
                .expectHeader()
                .value("X-Correlation-Id", v -> assertThat(v).doesNotContain("<"));
    }

    @Test
    void unknownPathIs404InStandardEnvelope() {
        web.get()
                .uri("/api/v1/nothing/here")
                .header(HttpHeaders.AUTHORIZATION, TOKEN)
                .exchange()
                .expectStatus()
                .isNotFound()
                .expectBody()
                .jsonPath("$.error.code")
                .isEqualTo("NOT_FOUND")
                .jsonPath("$.traceId")
                .isNotEmpty();
    }

    @Test
    void unreachableServiceIs503InStandardEnvelope() {
        web.get()
                .uri("/api/v1/down/anything")
                .header(HttpHeaders.AUTHORIZATION, TOKEN)
                .exchange()
                .expectStatus()
                .isEqualTo(503)
                .expectBody()
                .jsonPath("$.error.code")
                .isEqualTo("SERVICE_UNAVAILABLE");
    }

    @Test
    void addsSecurityHeaders() {
        web.get()
                .uri("/api/v1/hello")
                .exchange()
                .expectHeader()
                .valueEquals("X-Content-Type-Options", "nosniff")
                .expectHeader()
                .valueEquals("X-Frame-Options", "DENY")
                .expectHeader()
                .valueEquals("Referrer-Policy", "no-referrer");
    }

    @Test
    void headersAlsoSentByTheServiceAppearExactlyOnce() {
        HttpHeaders headers = web.get()
                .uri("/api/v1/hello")
                .header("X-Correlation-Id", "abc12345-single-value")
                .exchange()
                .returnResult(String.class)
                .getResponseHeaders();

        assertThat(headers.get("X-Correlation-Id")).containsExactly("abc12345-single-value");
        assertThat(headers.get("X-Frame-Options")).as("gateway value wins").containsExactly("DENY");
    }

    @Test
    void corsAllowsTheFrontendOriginOnlyEvenOn401() {
        web.options()
                .uri("/api/v1/platform/modules")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus()
                .isOk()
                .expectHeader()
                .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173");

        web.options()
                .uri("/api/v1/platform/modules")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus()
                .isForbidden();

        web.get()
                .uri("/api/v1/platform/modules")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectHeader()
                .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173");
    }

    @Test
    void reportsRateLimitHeaders() {
        web.get()
                .uri("/api/v1/hello")
                .exchange()
                .expectHeader()
                .valueEquals("X-RateLimit-Limit", "1000")
                .expectHeader()
                .exists("X-RateLimit-Remaining");
    }

    private static int freePort() {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
