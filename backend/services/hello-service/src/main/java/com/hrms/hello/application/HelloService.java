package com.hrms.hello.application;

import java.time.Clock;
import java.time.Instant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Service;

@Service
public class HelloService {

    private final Clock clock;
    private final String version;

    public HelloService(Clock clock, ObjectProvider<BuildProperties> buildProperties) {
        this.clock = clock;
        BuildProperties props = buildProperties.getIfAvailable();
        this.version = props != null ? props.getVersion() : "dev";
    }

    public ServiceInfo hello() {
        return new ServiceInfo("hello-service", version, "UP", Instant.now(clock));
    }

    public record ServiceInfo(String service, String version, String status, Instant serverTime) {}
}
