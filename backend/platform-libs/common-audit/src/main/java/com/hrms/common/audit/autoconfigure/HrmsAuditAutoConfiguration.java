package com.hrms.common.audit.autoconfigure;

import com.hrms.common.audit.actor.ActorContext;
import com.hrms.common.audit.actor.ActorFilter;
import com.hrms.common.audit.event.AuditEventListener;
import com.hrms.common.audit.event.AuditEventPublisher;
import com.hrms.common.audit.event.LoggingAuditEventPublisher;
import com.hrms.common.tenant.autoconfigure.HrmsTenantAutoConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.EventType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Audit wiring. Services must NOT add their own {@code @EnableJpaAuditing}; this enables it with the
 * HRMS actor and UTC clock.
 */
@AutoConfiguration(after = {HibernateJpaAutoConfiguration.class, HrmsTenantAutoConfiguration.class})
@EnableJpaAuditing(auditorAwareRef = "hrmsAuditorAware", dateTimeProviderRef = "hrmsAuditDateTimeProvider")
public class HrmsAuditAutoConfiguration {

    /** After the tenant filter, before Spring Security. */
    public static final int ACTOR_FILTER_ORDER = HrmsTenantAutoConfiguration.TENANT_FILTER_ORDER + 10;

    @Bean
    @ConditionalOnMissingBean
    public Clock hrmsClock() {
        return Clock.systemUTC();
    }

    @Bean
    public AuditorAware<UUID> hrmsAuditorAware() {
        return () -> Optional.of(ActorContext.currentOrSystem());
    }

    @Bean
    public DateTimeProvider hrmsAuditDateTimeProvider(Clock clock) {
        return () -> Optional.of(Instant.now(clock));
    }

    @Bean
    @ConditionalOnMissingBean
    public AuditEventPublisher auditEventPublisher() {
        return new LoggingAuditEventPublisher();
    }

    /** Attaches the audit listener to every Hibernate SessionFactory once it exists. */
    @Bean
    public SmartInitializingSingleton auditEventListenerRegistrar(
            ObjectProvider<EntityManagerFactory> emfs, AuditEventPublisher publisher, Clock clock) {
        return () -> {
            AuditEventListener listener = new AuditEventListener(publisher, clock);
            emfs.orderedStream().forEach(emf -> {
                EventListenerRegistry registry = emf.unwrap(SessionFactoryImplementor.class)
                        .getServiceRegistry()
                        .getService(EventListenerRegistry.class);
                registry.appendListeners(EventType.POST_INSERT, listener);
                registry.appendListeners(EventType.POST_UPDATE, listener);
                registry.appendListeners(EventType.POST_DELETE, listener);
            });
        };
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebAuditConfiguration {

        @Bean
        public FilterRegistrationBean<ActorFilter> actorFilter() {
            FilterRegistrationBean<ActorFilter> reg = new FilterRegistrationBean<>(new ActorFilter());
            reg.setOrder(ACTOR_FILTER_ORDER);
            return reg;
        }
    }
}
