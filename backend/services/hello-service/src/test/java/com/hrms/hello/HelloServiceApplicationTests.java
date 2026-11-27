package com.hrms.hello;

import static org.assertj.core.api.Assertions.assertThat;

import com.hrms.hello.application.HelloService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Starts the full service against a real MySQL in Docker, runs Flyway, and reads the seeded row.
 * Skipped automatically on machines without Docker; always runs in CI.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class HelloServiceApplicationTests {

    @Container
    @ServiceConnection
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4.7").withDatabaseName("hrms_hello");

    @Autowired
    private HelloService helloService;

    @Test
    void startsAndReadsFromOwnDatabase() {
        HelloService.ServiceInfo info = helloService.hello();

        assertThat(info.database()).isEqualTo("hrms_hello");
        assertThat(info.greeting()).contains("Flyway V1");
    }
}
