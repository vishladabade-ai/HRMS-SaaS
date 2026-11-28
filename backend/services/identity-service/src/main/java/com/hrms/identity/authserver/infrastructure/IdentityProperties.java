package com.hrms.identity.authserver.infrastructure;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.core.io.Resource;

/**
 * {@code hrms.identity.*}
 *
 * @param issuer token issuer URL; services validate it (hrms.security.jwt.issuer / hrms.gateway.jwt.issuer)
 * @param accessTokenTtl lifetime of access tokens (ACC-002: 15 minutes)
 * @param signingKey RSA key pair in PEM files (local: the DevToken keys, so services already trust them)
 * @param clients browser/mobile apps allowed to log users in (public clients, PKCE required)
 * @param allowedOrigins origins allowed to call /oauth2/token and /userinfo from the browser
 * @param lockout failed-login protection (ACC-005)
 * @param bootstrap first-start accounts
 */
@ConfigurationProperties("hrms.identity")
public record IdentityProperties(
        String issuer,
        @DefaultValue("15m") Duration accessTokenTtl,
        SigningKey signingKey,
        List<Client> clients,
        @DefaultValue("http://localhost:5173") List<String> allowedOrigins,
        @DefaultValue Lockout lockout,
        @DefaultValue Bootstrap bootstrap) {

    public IdentityProperties {
        clients = clients == null ? List.of() : List.copyOf(clients);
        allowedOrigins = List.copyOf(allowedOrigins);
    }

    public record SigningKey(Resource privateKeyLocation, Resource publicKeyLocation) {}

    public record Client(
            String clientId, String name, List<String> redirectUris, List<String> postLogoutRedirectUris) {}

    public record Lockout(@DefaultValue("5") int maxAttempts, @DefaultValue("15m") Duration duration) {}

    /**
     * @param enabled create first-start data
     * @param platformAdmin the first Product Owner (created only when no platform user exists)
     * @param demoTenant optional local-development tenant admin (tenant id must already exist in platform-service later)
     */
    public record Bootstrap(@DefaultValue("false") boolean enabled, Admin platformAdmin, DemoTenant demoTenant) {}

    public record Admin(String email, String name, String password) {}

    public record DemoTenant(UUID tenantId, String adminEmail, String adminName, String adminPassword) {}
}
