package com.hrms.common.tenant.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrms.common.tenant.HeaderTenantResolver;
import com.hrms.common.tenant.HibernateTenantResolver;
import com.hrms.common.tenant.TenantAwareTaskDecorator;
import com.hrms.common.tenant.TenantFilter;
import com.hrms.common.tenant.TenantProperties;
import com.hrms.common.tenant.TenantResolver;
import com.hrms.common.tenant.guard.TenantStatementInspector;
import com.hrms.common.tenant.guard.TenantTableRegistry;
import com.hrms.common.web.autoconfigure.HrmsWebAutoConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import org.hibernate.cfg.AvailableSettings;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;

/** Tenant isolation wiring (ADR 0001). Present in every service that depends on common-tenant. */
@AutoConfiguration(before = HibernateJpaAutoConfiguration.class, after = HrmsWebAutoConfiguration.class)
@EnableConfigurationProperties(TenantProperties.class)
public class HrmsTenantAutoConfiguration {

    /** After the correlation-id filter, before Spring Security (-100) and everything else. */
    public static final int TENANT_FILTER_ORDER = HrmsWebAutoConfiguration.CORRELATION_FILTER_ORDER + 10;

    @Bean
    @ConditionalOnMissingBean
    public TenantTableRegistry tenantTableRegistry() {
        return new TenantTableRegistry();
    }

    @Bean
    @ConditionalOnMissingBean(TaskDecorator.class)
    public TaskDecorator tenantAwareTaskDecorator() {
        return new TenantAwareTaskDecorator();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(EntityManagerFactory.class)
    static class JpaTenantConfiguration {

        @Bean
        public HibernatePropertiesCustomizer tenantHibernateProperties(
                TenantTableRegistry registry, TenantProperties props) {
            return hibernateProps -> {
                hibernateProps.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, new HibernateTenantResolver());
                hibernateProps.put(
                        AvailableSettings.STATEMENT_INSPECTOR,
                        new TenantStatementInspector(registry, props.guardMode()));
            };
        }

        /** Fills the registry once the metamodel exists; until then the guard has nothing to check. */
        @Bean
        public SmartInitializingSingleton tenantTableRegistryInitializer(
                TenantTableRegistry registry, ObjectProvider<EntityManagerFactory> emfs) {
            return () -> emfs.orderedStream().forEach(registry::registerFrom);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebTenantConfiguration {

        @Bean
        @ConditionalOnMissingBean(HeaderTenantResolver.class)
        public HeaderTenantResolver headerTenantResolver(TenantProperties props) {
            return new HeaderTenantResolver(props.header());
        }

        @Bean
        public FilterRegistrationBean<TenantFilter> tenantFilter(
                List<TenantResolver> resolvers, TenantProperties props, ObjectMapper objectMapper) {
            FilterRegistrationBean<TenantFilter> reg =
                    new FilterRegistrationBean<>(new TenantFilter(resolvers, props, objectMapper));
            reg.setOrder(TENANT_FILTER_ORDER);
            return reg;
        }
    }
}
