package com.hrms.common.test.db;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.annotation.AliasFor;
import org.springframework.test.context.ContextConfiguration;

/**
 * Full Spring Boot test against a real MySQL (see {@link MySqlTestDatabase}). Skipped when no MySQL
 * is available. Give each suite its own database:
 *
 * <pre>
 * &#64;HrmsIntegrationTest(properties = "hrms.test.database=hrms_core_hr_test")
 * class EmployeeApiTest { ... }
 * </pre>
 *
 * Services use their Flyway migrations as usual; libraries may add
 * {@code spring.jpa.hibernate.ddl-auto=create-drop}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@ExtendWith(MySqlAvailableCondition.class)
@SpringBootTest
@ContextConfiguration(initializers = MySqlTestDatabaseInitializer.class)
public @interface HrmsIntegrationTest {

    @AliasFor(annotation = SpringBootTest.class, attribute = "properties")
    String[] properties() default {};

    @AliasFor(annotation = SpringBootTest.class, attribute = "webEnvironment")
    SpringBootTest.WebEnvironment webEnvironment() default SpringBootTest.WebEnvironment.MOCK;
}
