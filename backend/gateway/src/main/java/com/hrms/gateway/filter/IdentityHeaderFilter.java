package com.hrms.gateway.filter;

import com.hrms.gateway.config.GatewayProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Services trust {@code X-Tenant-Id} and {@code X-User-Id} because only the gateway may set them. So
 * unless explicitly configured otherwise (local development before login exists), any such header
 * sent by a client is removed here.
 */
@Component
public class IdentityHeaderFilter implements WebFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(IdentityHeaderFilter.class);

    private final boolean trustClient;

    public IdentityHeaderFilter(GatewayProperties props) {
        this.trustClient = props.trustClientIdentityHeaders();
        if (trustClient) {
            log.warn("hrms.gateway.trust-client-identity-headers=true: clients can choose tenant and user."
                    + " Local development only; never enable in a shared environment.");
        }
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (trustClient) {
            return chain.filter(exchange);
        }
        HttpHeaders headers = exchange.getRequest().getHeaders();
        if (!headers.containsKey(GatewayHeaders.TENANT_ID) && !headers.containsKey(GatewayHeaders.USER_ID)) {
            return chain.filter(exchange);
        }
        return chain.filter(exchange.mutate()
                .request(r -> r.headers(h -> {
                    h.remove(GatewayHeaders.TENANT_ID);
                    h.remove(GatewayHeaders.USER_ID);
                }))
                .build());
    }

    @Override
    public int getOrder() {
        return CorrelationIdFilter.ORDER + 10;
    }
}
