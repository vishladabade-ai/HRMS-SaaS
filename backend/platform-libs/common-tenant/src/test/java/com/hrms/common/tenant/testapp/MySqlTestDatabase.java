package com.hrms.common.tenant.testapp;

import org.junit.jupiter.api.Assumptions;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;

/**
 * Real MySQL for integration tests, in this order:
 * <ol>
 *   <li>{@code HRMS_TEST_DB_URL} / {@code HRMS_TEST_DB_USER} / {@code HRMS_TEST_DB_PASSWORD}: an
 *       existing server (local development without Docker);</li>
 *   <li>a Testcontainers MySQL 8.4 (CI and Docker users);</li>
 *   <li>otherwise the test class is skipped.</li>
 * </ol>
 * Moves to common-test in S2-06.
 */
public final class MySqlTestDatabase {

    private static MySQLContainer<?> container;

    private MySqlTestDatabase() {}

    public static void assumeAvailable() {
        Assumptions.assumeTrue(
                System.getenv("HRMS_TEST_DB_URL") != null
                        || DockerClientFactory.instance().isDockerAvailable(),
                "No MySQL: set HRMS_TEST_DB_URL or start Docker");
    }

    public static synchronized void register(DynamicPropertyRegistry registry) {
        String url = System.getenv("HRMS_TEST_DB_URL");
        if (url != null) {
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> envOr("HRMS_TEST_DB_USER", "root"));
            registry.add("spring.datasource.password", () -> envOr("HRMS_TEST_DB_PASSWORD", ""));
            return;
        }
        if (container == null) {
            container = new MySQLContainer<>("mysql:8.4.7").withDatabaseName("hrms_libtest");
            container.start();
        }
        registry.add("spring.datasource.url", container::getJdbcUrl);
        registry.add("spring.datasource.username", container::getUsername);
        registry.add("spring.datasource.password", container::getPassword);
    }

    private static String envOr(String name, String dflt) {
        String v = System.getenv(name);
        return v == null ? dflt : v;
    }
}
