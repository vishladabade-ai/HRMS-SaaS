package com.hrms.common.tenant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrms.common.web.error.ApiErrorResponse;
import com.hrms.common.web.error.HrmsException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Establishes {@link TenantContext} for each request and always clears it afterwards. Requests to
 * tenant-required paths without a valid tenant are rejected before reaching any controller.
 */
public class TenantFilter extends OncePerRequestFilter {

    public static final String MDC_KEY = "tenantId";

    private final List<TenantResolver> resolvers;
    private final TenantProperties properties;
    private final ObjectMapper objectMapper;
    private final AntPathMatcher matcher = new AntPathMatcher();

    public TenantFilter(List<TenantResolver> resolvers, TenantProperties properties, ObjectMapper objectMapper) {
        this.resolvers = List.copyOf(resolvers);
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        UUID tenant;
        try {
            tenant = resolve(request).orElse(null);
            if (tenant == null && isTenantRequired(request)) {
                throw new TenantMissingException();
            }
        } catch (HrmsException e) {
            writeError(response, e);
            return;
        }

        if (tenant == null) {
            chain.doFilter(request, response);
            return;
        }
        TenantContext.set(tenant);
        MDC.put(MDC_KEY, tenant.toString());
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            MDC.remove(MDC_KEY);
        }
    }

    private Optional<UUID> resolve(HttpServletRequest request) {
        for (TenantResolver resolver : resolvers) {
            Optional<UUID> tenant = resolver.resolve(request);
            if (tenant.isPresent()) {
                return tenant;
            }
        }
        return Optional.empty();
    }

    boolean isTenantRequired(HttpServletRequest request) {
        if (properties.mode() != TenantProperties.Mode.REQUIRED) {
            return false;
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (properties.publicPaths().stream().anyMatch(p -> matcher.match(p, path))) {
            return false;
        }
        return properties.requiredPaths().stream().anyMatch(p -> matcher.match(p, path));
    }

    private void writeError(HttpServletResponse response, HrmsException e) throws IOException {
        response.setStatus(e.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), ApiErrorResponse.of(e.toApiError()));
    }
}
