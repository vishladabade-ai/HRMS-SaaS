package com.hrms.hello;

import static org.assertj.core.api.Assertions.assertThat;

import com.hrms.common.test.db.HrmsIntegrationTest;
import com.hrms.hello.application.HelloService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Starts the full service against real MySQL in its own test database, runs the Flyway migrations
 * and reads the seeded row. Skipped when no MySQL is available.
 */
@HrmsIntegrationTest(properties = "hrms.test.database=hrms_hello_test")
class HelloServiceApplicationTests {

    @Autowired
    private HelloService helloService;

    @Test
    void startsAndReadsFromOwnDatabase() {
        HelloService.ServiceInfo info = helloService.hello();

        assertThat(info.database()).isEqualTo("hrms_hello_test");
        assertThat(info.greeting()).contains("Flyway V1");
    }
}
