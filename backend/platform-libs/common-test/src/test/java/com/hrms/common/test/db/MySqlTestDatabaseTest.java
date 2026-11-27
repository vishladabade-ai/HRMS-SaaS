package com.hrms.common.test.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MySqlTestDatabaseTest {

    @Test
    void swapsDatabaseKeepingParameters() {
        assertThat(MySqlTestDatabase.withDatabase(
                        "jdbc:mysql://127.0.0.1:3306/hrms_libtest?sslMode=DISABLED&x=1", "hrms_core_hr_test"))
                .isEqualTo("jdbc:mysql://127.0.0.1:3306/hrms_core_hr_test?sslMode=DISABLED&x=1");
        assertThat(MySqlTestDatabase.withDatabase("jdbc:mysql://localhost:49153/test", "hrms_a"))
                .isEqualTo("jdbc:mysql://localhost:49153/hrms_a");
        assertThat(MySqlTestDatabase.withDatabase("jdbc:mysql://localhost:3306/", "hrms_a"))
                .isEqualTo("jdbc:mysql://localhost:3306/hrms_a");
    }

    @Test
    void rejectsUnsafeDatabaseNames() {
        assertThatThrownBy(() -> MySqlTestDatabase.propertiesFor("x`; drop database y; --"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MySqlTestDatabase.propertiesFor("Hrms")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNonMysqlUrls() {
        assertThatThrownBy(() -> MySqlTestDatabase.withDatabase("jdbc:postgresql://h/db", "a"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
