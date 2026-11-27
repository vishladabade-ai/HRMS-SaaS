package com.hrms.gateway;

import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/** Rate limiting is per authenticated user: one user hitting the limit does not block another. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"hrms.gateway.rate-limit.requests-per-window=5", "hrms.gateway.rate-limit.window=60s"})
class GatewayHardeningTest {

    static final StubService PLATFORM = new StubService("platform-service");

    @DynamicPropertySource
    static void routes(DynamicPropertyRegistry registry) {
        registry.add("hrms.gateway.jwt.public-key-location", GatewayTokens::publicKeyLocation);
        registry.add("hrms.gateway.routes.platform.uri", PLATFORM::url);
        registry.add("hrms.gateway.routes.hello.uri", PLATFORM::url);
    }

    @AfterAll
    static void stop() {
        PLATFORM.close();
    }

    @Autowired
    private WebTestClient web;

    @Test
    void limitsEachUserSeparately() {
        UUID tenant = UUID.randomUUID();
        String alice = GatewayTokens.tenantUser(UUID.randomUUID(), tenant);
        String bob = GatewayTokens.tenantUser(UUID.randomUUID(), tenant);

        for (int i = 1; i <= 5; i++) {
            call(alice).expectStatus().isOk();
        }
        call(alice)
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

        call(bob).expectStatus().isOk();
        web.get().uri("/actuator/health").exchange().expectStatus().isOk();
    }

    private WebTestClient.ResponseSpec call(String token) {
        return web.get()
                .uri("/api/v1/platform/modules")
                .header(HttpHeaders.AUTHORIZATION, token)
                .exchange();
    }
}
