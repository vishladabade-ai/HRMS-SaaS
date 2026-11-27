package com.hrms.common.security.web;

import com.hrms.common.audit.actor.ActorContext;
import com.hrms.common.security.HrmsAuthentication;
import com.hrms.common.security.HrmsPrincipal;
import com.hrms.common.tenant.TenantContext;
import com.hrms.common.web.error.ErrorCodes;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Runs right after token authentication. The validated token is the source of truth:
 * <ul>
 *   <li>the tenant from {@code X-Tenant-Id} (already in TenantContext) must equal the token's tenant,
 *       and a tenant user without the header gets the token's tenant;</li>
 *   <li>{@code X-User-Id}, if present, must equal the token subject;</li>
 *   <li>the actor recorded by audit and events is the token subject.</li>
 * </ul>
 * Mismatches are 403 (a caller trying to act in another tenant), never silently corrected.
 */
public class IdentityConsistencyFilter extends OncePerRequestFilter {

    private final SecurityErrorWriter errors;

    public IdentityConsistencyFilter(SecurityErrorWriter errors) {
        this.errors = errors;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof HrmsAuthentication hrms)) {
            chain.doFilter(request, response);
            return;
        }
        HrmsPrincipal user = hrms.getPrincipal();

        Optional<UUID> headerTenant = TenantContext.current();
        if (headerTenant.isPresent() && !headerTenant.equals(user.tenant())) {
            errors.write(
                    response,
                    HttpStatus.FORBIDDEN,
                    ErrorCodes.TENANT_MISMATCH,
                    "The token is not valid for this tenant");
            return;
        }
        String headerUser = request.getHeader("X-User-Id");
        if (headerUser != null && !headerUser.equalsIgnoreCase(user.userId().toString())) {
            errors.write(
                    response,
                    HttpStatus.FORBIDDEN,
                    ErrorCodes.IDENTITY_MISMATCH,
                    "User header does not match the token");
            return;
        }

        try (ActorContext.Scope actor = ActorContext.bind(user.userId());
                TenantContext.Scope tenant = bindTenantIfMissing(headerTenant, user)) {
            chain.doFilter(request, response);
        }
    }

    private static TenantContext.Scope bindTenantIfMissing(Optional<UUID> headerTenant, HrmsPrincipal user) {
        if (headerTenant.isEmpty() && user.tenantId() != null) {
            return TenantContext.bind(user.tenantId());
        }
        return () -> {};
    }
}
