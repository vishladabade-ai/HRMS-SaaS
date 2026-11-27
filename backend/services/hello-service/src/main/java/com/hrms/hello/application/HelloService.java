package com.hrms.hello.application;

import com.hrms.hello.domain.Greeting;
import com.hrms.hello.domain.GreetingRepository;
import java.time.Clock;
import java.time.Instant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HelloService {

    private final Clock clock;
    private final GreetingRepository greetings;
    private final String version;

    public HelloService(Clock clock, GreetingRepository greetings, ObjectProvider<BuildProperties> buildProperties) {
        this.clock = clock;
        this.greetings = greetings;
        BuildProperties props = buildProperties.getIfAvailable();
        this.version = props != null ? props.getVersion() : "dev";
    }

    @Transactional(readOnly = true)
    public ServiceInfo hello() {
        String message = greetings
                .findFirstByOrderByCreatedAtAsc()
                .map(Greeting::getMessage)
                .orElse("(no greeting rows)");
        return new ServiceInfo(
                "hello-service", version, "UP", greetings.currentDatabase(), message, Instant.now(clock));
    }

    public record ServiceInfo(
            String service, String version, String status, String database, String greeting, Instant serverTime) {}
}
