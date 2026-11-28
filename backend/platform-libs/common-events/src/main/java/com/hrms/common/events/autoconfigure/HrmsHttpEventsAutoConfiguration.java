package com.hrms.common.events.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrms.common.events.http.HttpEventForwarder;
import com.hrms.common.events.http.HttpEventsProperties;
import com.hrms.common.events.http.InboundEventController;
import com.hrms.common.events.outbox.InboundEventStore;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

/**
 * Event push between services over HTTP (ADR 0003). Sending: one outbox handler per
 * {@code hrms.events.http.subscriptions} entry. Receiving: {@code POST /internal/events} when
 * {@code hrms.events.http.receiver.enabled=true}.
 */
@AutoConfiguration(after = HrmsEventsAutoConfiguration.class)
@EnableConfigurationProperties(HttpEventsProperties.class)
public class HrmsHttpEventsAutoConfiguration {

    /** Registers an HttpEventForwarder bean per subscription, so the existing dispatcher picks each up. */
    @Bean
    public static BeanDefinitionRegistryPostProcessor httpEventForwarderRegistrar() {
        return new ForwarderRegistrar();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnProperty(name = "hrms.events.http.receiver.enabled", havingValue = "true")
    static class ReceiverConfiguration {

        @Bean
        public InboundEventStore inboundEventStore(JdbcTemplate jdbc, ObjectMapper mapper, Clock clock) {
            return new InboundEventStore(jdbc, mapper, clock);
        }

        @Bean
        public InboundEventController inboundEventController(
                HttpEventsProperties props, InboundEventStore store, ObjectMapper mapper, Clock clock) {
            if (props.receiver().secrets().isEmpty()) {
                throw new IllegalStateException(
                        "hrms.events.http.receiver.enabled=true needs hrms.events.http.receiver.secrets");
            }
            return new InboundEventController(props.receiver(), store, mapper, clock);
        }
    }

    static final class ForwarderRegistrar implements BeanDefinitionRegistryPostProcessor, EnvironmentAware {

        private Environment environment;

        @Override
        public void setEnvironment(Environment environment) {
            this.environment = environment;
        }

        @Override
        public void postProcessBeanDefinitionRegistry(BeanDefinitionRegistry registry) {
            List<HttpEventsProperties.Subscription> subscriptions = Binder.get(environment)
                    .bind("hrms.events.http.subscriptions", Bindable.listOf(HttpEventsProperties.Subscription.class))
                    .orElse(List.of());
            String source = environment.getProperty(
                    "hrms.events.source", environment.getProperty("spring.application.name", "unknown-service"));
            Duration connect =
                    environment.getProperty("hrms.events.http.connect-timeout", Duration.class, Duration.ofSeconds(2));
            Duration read =
                    environment.getProperty("hrms.events.http.read-timeout", Duration.class, Duration.ofSeconds(10));
            ConfigurableListableBeanFactory beans = (ConfigurableListableBeanFactory) registry;
            for (HttpEventsProperties.Subscription s : subscriptions) {
                RootBeanDefinition definition = new RootBeanDefinition(
                        HttpEventForwarder.class,
                        () -> new HttpEventForwarder(
                                s,
                                source,
                                restClient(connect, read),
                                beans.getBean(ObjectMapper.class),
                                beans.getBean(Clock.class)));
                registry.registerBeanDefinition("httpEventForwarder-" + s.name(), definition);
            }
        }

        @Override
        public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
            // nothing
        }

        private static RestClient restClient(Duration connect, Duration read) {
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                    HttpClient.newBuilder().connectTimeout(connect).build());
            factory.setReadTimeout(read);
            return RestClient.builder().requestFactory(factory).build();
        }
    }
}
