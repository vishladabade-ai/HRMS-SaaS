package com.hrms.common.events.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrms.common.events.EventActorResolver;
import com.hrms.common.events.EventHandler;
import com.hrms.common.events.EventPublisher;
import com.hrms.common.events.outbox.OutboxDispatcher;
import com.hrms.common.events.outbox.OutboxEventPublisher;
import com.hrms.common.events.outbox.OutboxProperties;
import com.hrms.common.events.outbox.OutboxSchemaCheck;
import com.hrms.common.events.outbox.OutboxWorker;
import java.time.Clock;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/** Outbox publishing and in-service delivery (ADR 0003; no message broker yet). */
@AutoConfiguration(
        after = {
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class,
            JdbcTemplateAutoConfiguration.class
        })
@EnableConfigurationProperties(OutboxProperties.class)
public class HrmsEventsAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public EventActorResolver noEventActorResolver() {
        return Optional::empty;
    }

    @Bean
    @ConditionalOnMissingBean
    public Clock hrmsEventsClock() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnMissingBean
    public EventPublisher eventPublisher(
            JdbcTemplate jdbc,
            ObjectMapper mapper,
            EventActorResolver actors,
            Clock clock,
            OutboxProperties props,
            Environment env) {
        String source =
                props.source() != null ? props.source() : env.getProperty("spring.application.name", "unknown-service");
        return new OutboxEventPublisher(jdbc, mapper, actors, clock, source);
    }

    @Bean
    public OutboxSchemaCheck outboxSchemaCheck(JdbcTemplate jdbc) {
        return new OutboxSchemaCheck(jdbc);
    }

    @Bean
    public OutboxDispatcher outboxDispatcher(
            JdbcTemplate jdbc,
            PlatformTransactionManager txManager,
            ObjectProvider<EventHandler> handlers,
            ObjectMapper mapper,
            OutboxProperties props,
            Clock clock) {
        return new OutboxDispatcher(jdbc, txManager, handlers.orderedStream().toList(), mapper, props, clock);
    }

    @Bean
    @ConditionalOnProperty(name = "hrms.events.dispatcher-enabled", havingValue = "true", matchIfMissing = true)
    public OutboxWorker outboxWorker(OutboxDispatcher dispatcher, OutboxProperties props, Clock clock) {
        return new OutboxWorker(dispatcher, props, clock);
    }
}
