package com.hrms.gateway.config;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code hrms.gateway.*}
 *
 * @param routes path prefix → downstream base URL, e.g. {@code /api/v1/platform} → {@code http://localhost:8082}
 * @param allowedOrigins browser origins allowed by CORS
 * @param trustClientIdentityHeaders whether {@code X-Tenant-Id}/{@code X-User-Id} from the caller are passed
 *     on. Only {@code true} until login (S2-03) exists; afterwards the gateway derives them from the token
 *     and strips anything a client sends.
 * @param rateLimit request limits per caller
 */
@ConfigurationProperties("hrms.gateway")
public record GatewayProperties(
        Map<String, Route> routes,
        @DefaultValue("http://localhost:5173") List<String> allowedOrigins,
        @DefaultValue("false") boolean trustClientIdentityHeaders,
        @DefaultValue RateLimit rateLimit) {

    public GatewayProperties {
        routes = routes == null ? Map.of() : Map.copyOf(routes);
        allowedOrigins = List.copyOf(allowedOrigins);
    }

    /** One downstream service. */
    public record Route(String pathPrefix, String uri) {}

    /**
     * @param store {@code memory} (single instance, local dev) or {@code redis} (shared across gateway instances)
     * @param requestsPerWindow allowed requests per caller per window
     * @param window window length
     */
    public record RateLimit(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("memory") String store,
            @DefaultValue("300") int requestsPerWindow,
            @DefaultValue("60s") Duration window) {}
}
