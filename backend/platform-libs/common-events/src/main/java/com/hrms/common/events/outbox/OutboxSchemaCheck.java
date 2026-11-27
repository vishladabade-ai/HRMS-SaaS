package com.hrms.common.events.outbox;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Fails fast at startup, with instructions, when the outbox tables are missing. */
public class OutboxSchemaCheck implements SmartInitializingSingleton {

    private final JdbcTemplate jdbc;

    public OutboxSchemaCheck(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void afterSingletonsInstantiated() {
        try {
            jdbc.queryForList("select id from outbox_event where 1 = 0");
            jdbc.queryForList("select event_id from processed_event where 1 = 0");
        } catch (DataAccessException e) {
            throw new IllegalStateException(
                    "common-events needs the outbox_event and processed_event tables. Copy"
                            + " META-INF/hrms/events-schema.sql (common-events jar, or"
                            + " docs/design/events-schema.sql) into a Flyway migration of this service.",
                    e);
        }
    }
}
