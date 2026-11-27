package com.hrms.common.test.db;

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/** Points the test context's datasource at the suite's own MySQL database ({@code hrms.test.database}). */
public class MySqlTestDatabaseInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    public static final String DATABASE_PROPERTY = "hrms.test.database";

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        String database = context.getEnvironment().getProperty(DATABASE_PROPERTY, MySqlTestDatabase.DEFAULT_DATABASE);
        TestPropertyValues.of(MySqlTestDatabase.propertiesFor(database)).applyTo(context);
    }
}
