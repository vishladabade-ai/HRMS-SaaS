package com.hrms.common.test.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;

/**
 * Real MySQL for integration tests. Source, in order:
 * <ol>
 *   <li>{@code HRMS_TEST_DB_URL} (+ {@code HRMS_TEST_DB_USER}, {@code HRMS_TEST_DB_PASSWORD}): an existing
 *       server, e.g. the local {@code .tools} MySQL. The user needs CREATE DATABASE rights;</li>
 *   <li>one shared Testcontainers MySQL 8.4 when Docker is available (CI);</li>
 *   <li>otherwise tests annotated {@link HrmsIntegrationTest} are skipped.</li>
 * </ol>
 * Each test suite gets its own database ({@code hrms.test.database}), created on demand, so suites
 * never share tables and never touch a service's real development database.
 */
public final class MySqlTestDatabase {

    public static final String DEFAULT_DATABASE = "hrms_test";
    static final String IMAGE = "mysql:8.4.7";

    private static final Pattern NAME = Pattern.compile("^[a-z][a-z0-9_]{0,63}$");
    private static final Pattern JDBC_URL = Pattern.compile("^(jdbc:mysql://[^/?]+/)([^?]*)(\\?.*)?$");

    private static MySQLContainer<?> container;

    private MySqlTestDatabase() {}

    public static boolean isAvailable() {
        return System.getenv("HRMS_TEST_DB_URL") != null || isDockerAvailable();
    }

    /** Spring datasource properties for {@code database}, creating it if needed. */
    public static synchronized Map<String, String> propertiesFor(String database) {
        if (!NAME.matcher(database).matches()) {
            throw new IllegalArgumentException("Invalid test database name: " + database);
        }
        String baseUrl;
        String user;
        String password;
        String envUrl = System.getenv("HRMS_TEST_DB_URL");
        if (envUrl != null) {
            baseUrl = envUrl;
            user = envOr("HRMS_TEST_DB_USER", "root");
            password = envOr("HRMS_TEST_DB_PASSWORD", "");
        } else {
            MySQLContainer<?> c = container();
            baseUrl = c.getJdbcUrl();
            user = "root";
            password = c.getPassword();
        }
        createIfMissing(baseUrl, user, password, database);
        return Map.of(
                "spring.datasource.url", withDatabase(baseUrl, database),
                "spring.datasource.username", user,
                "spring.datasource.password", password);
    }

    /** {@code jdbc:mysql://h:3306/a?x=1} + {@code b} → {@code jdbc:mysql://h:3306/b?x=1}. */
    static String withDatabase(String jdbcUrl, String database) {
        Matcher m = JDBC_URL.matcher(jdbcUrl);
        if (!m.matches()) {
            throw new IllegalArgumentException("Expected jdbc:mysql://host:port/db[?params], got " + jdbcUrl);
        }
        return m.group(1) + database + (m.group(3) == null ? "" : m.group(3));
    }

    private static void createIfMissing(String url, String user, String password, String database) {
        try (Connection conn = DriverManager.getConnection(url, user, password);
                Statement st = conn.createStatement()) {
            st.execute("CREATE DATABASE IF NOT EXISTS `" + database
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot create test database " + database + " via " + url, e);
        }
    }

    private static MySQLContainer<?> container() {
        if (container == null) {
            container = new MySQLContainer<>(IMAGE).withDatabaseName(DEFAULT_DATABASE);
            container.start();
        }
        return container;
    }

    private static boolean isDockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static String envOr(String name, String dflt) {
        String v = System.getenv(name);
        return v == null ? dflt : v;
    }
}
