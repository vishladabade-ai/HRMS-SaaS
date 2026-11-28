package com.hrms.identity.authserver.infrastructure;

import com.hrms.identity.account.application.BootstrapService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates first-start accounts when {@code hrms.identity.bootstrap.enabled=true}. */
@Component
public class BootstrapRunner implements ApplicationRunner {

    private final BootstrapService bootstrap;
    private final IdentityProperties props;

    public BootstrapRunner(BootstrapService bootstrap, IdentityProperties props) {
        this.bootstrap = bootstrap;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        IdentityProperties.Bootstrap config = props.bootstrap();
        if (!config.enabled()) {
            return;
        }
        if (config.platformAdmin() != null) {
            IdentityProperties.Admin admin = config.platformAdmin();
            bootstrap.ensurePlatform(admin.email(), admin.name(), admin.password());
        }
        IdentityProperties.DemoTenant demo = config.demoTenant();
        if (demo != null && demo.tenantId() != null) {
            bootstrap.ensureTenantAdmin(demo.tenantId(), demo.adminEmail(), demo.adminName(), demo.adminPassword());
        }
    }
}
