package com.hrms.gateway.security;

import com.hrms.gateway.filter.GatewayHeaders;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * After the token is validated, tells services who is calling: {@code X-User-Id} = token subject and
 * {@code X-Tenant-Id} = token tenant_id. Any client-sent values were already removed by
 * IdentityHeaderFilter, so these headers can only come from a valid token. Services still verify the
 * token themselves and check that it matches these headers.
 */
public class TokenIdentityFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(auth -> withIdentity(exchange, auth))
                .defaultIfEmpty(exchange)
                .flatMap(chain::filter);
    }

    private static ServerWebExchange withIdentity(ServerWebExchange exchange, JwtAuthenticationToken auth) {
        String user = auth.getToken().getSubject();
        String tenant = auth.getToken().getClaimAsString("tenant_id");
        return exchange.mutate()
                .request(r -> r.headers(h -> {
                    h.set(GatewayHeaders.USER_ID, user);
                    if (tenant != null && !tenant.isBlank()) {
                        h.set(GatewayHeaders.TENANT_ID, tenant);
                    } else {
                        h.remove(GatewayHeaders.TENANT_ID);
                    }
                }))
                .build();
    }
}
