package com.hrms.common.tenant;

import com.hrms.common.tenant.guard.GuardMode;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code hrms.tenant.*}
 *
 * @param mode REQUIRED (tenant services, default) or OPTIONAL (e.g. platform-service, public APIs)
 * @param header header set by the gateway
 * @param requiredPaths where a tenant is mandatory in REQUIRED mode
 * @param publicPaths exceptions to {@code requiredPaths}
 * @param guardMode what the SQL tenant guard does on unscoped SQL
 */
@ConfigurationProperties("hrms.tenant")
public record TenantProperties(
        @DefaultValue("REQUIRED") Mode mode,
        @DefaultValue("X-Tenant-Id") String header,
        @DefaultValue("/api/**") List<String> requiredPaths,
        @DefaultValue({}) List<String> publicPaths,
        @DefaultValue("ENFORCE") GuardMode guardMode) {

    public enum Mode {
        REQUIRED,
        OPTIONAL
    }
}
