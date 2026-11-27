package com.hrms.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/** Shared-environment settings: identity headers from clients stripped, small rate limit. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "hrms.gateway.trust-client-identity-headers=false",
            "hrms.gateway.rate-limit.requests-per-window=5",
            "hrms.gateway.rate-limit.window=60s",
        })
class GatewayHardeningTest {

    static final StubService HELLO = new StubService("hello-service");

    @DynamicPropertySource
    static void routes(DynamicPropertyRegistry registry) {
        registry.add("hrms.gateway.routes.hello.path-prefix", () -> "/api/v1/hello");
        registry.add("hrms.gateway.routes.hello.uri", HELLO::url);
        registry.add("hrms.gateway.routes.platform.uri", HELLO::url);
    }

    @AfterAll
    static void stop() {
        HELLO.close();
    }

    @Autowired
    private WebTestClient web;

    @Test
    void stripsClientIdentityHeadersAndThenRateLimits() {
        web.get()
                .uri("/api/v1/hello")
                .header("X-Tenant-Id", "spoofed-tenant")
                .header("X-User-Id", "spoofed-user")
                .exchange()
                .expectStatus()
                .isOk();
        assertThat(HELLO.lastHeader("X-Tenant-Id")).as("spoofed tenant removed").isNull();
        assertThat(HELLO.lastHeader("X-User-Id")).as("spoofed user removed").isNull();

        for (int i = 2; i <= 5; i++) {
            web.get().uri("/api/v1/hello").exchange().expectStatus().isOk();
        }
        web.get()
                .uri("/api/v1/hello")
                .exchange()
                .expectStatus()
                .isEqualTo(429)
                .expectHeader()
                .exists("Retry-After")
                .expectHeader()
                .valueEquals("X-RateLimit-Remaining", "0")
                .expectBody()
                .jsonPath("$.error.code")
                .isEqualTo("RATE_LIMITED")
                .jsonPath("$.traceId")
                .isNotEmpty();

        web.get().uri("/actuator/health").exchange().expectStatus().isOk();
    }
}
