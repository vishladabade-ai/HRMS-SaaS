package com.hrms.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.ServerSocket;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/** The S2-07 acceptance criteria, end to end through a real gateway and stub services. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "hrms.gateway.rate-limit.requests-per-window=1000",
            "hrms.gateway.trust-client-identity-headers=true"
        })
class GatewayTest {

    static final StubService PLATFORM = new StubService("platform-service");
    static final StubService HELLO = new StubService("hello-service");
    static final int CLOSED_PORT = freePort();

    @DynamicPropertySource
    static void routes(DynamicPropertyRegistry registry) {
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
    void routesByPathPrefixKeepingTheFullPath() {
        web.get()
                .uri("/api/v1/platform/modules?filter=category:eq:PAY")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.data.service")
                .isEqualTo("platform-service");
        assertThat(PLATFORM.lastPath()).isEqualTo("/api/v1/platform/modules?filter=category:eq:PAY");

        web.get()
                .uri("/api/v1/hello")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.data.service")
                .isEqualTo("hello-service");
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
                .exchange()
                .expectStatus()
                .isEqualTo(503)
                .expectBody()
                .jsonPath("$.error.code")
                .isEqualTo("SERVICE_UNAVAILABLE")
                .jsonPath("$.traceId")
                .isNotEmpty();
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
    void corsAllowsTheFrontendOriginOnly() {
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
    }

    @Test
    void identityHeadersPassWhenTrustedForLocalDevelopment() {
        web.get()
                .uri("/api/v1/hello")
                .header("X-Tenant-Id", "t-1")
                .header("X-User-Id", "u-1")
                .exchange();

        assertThat(HELLO.lastHeader("X-Tenant-Id")).isEqualTo("t-1");
        assertThat(HELLO.lastHeader("X-User-Id")).isEqualTo("u-1");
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
