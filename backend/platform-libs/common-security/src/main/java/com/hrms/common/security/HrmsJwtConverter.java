package com.hrms.common.security;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * Validated JWT → {@link HrmsAuthentication}. Rejects (401 INVALID_TOKEN) tokens whose identity
 * claims are malformed or inconsistent, e.g. a TENANT user without tenant_id.
 */
public class HrmsJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        HrmsPrincipal principal = toPrincipal(jwt);
        List<GrantedAuthority> authorities = new ArrayList<>();
        principal.permissions().forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
        principal.roles().forEach(r -> authorities.add(new SimpleGrantedAuthority("ROLE_" + r)));
        return new HrmsAuthentication(principal, jwt, authorities);
    }

    static HrmsPrincipal toPrincipal(Jwt jwt) {
        UUID user = uuid(jwt.getSubject(), "sub");
        if (user == null) {
            throw invalid("sub is required");
        }
        UserType type = userType(jwt.getClaimAsString("user_type"));
        UUID tenant = uuid(jwt.getClaimAsString("tenant_id"), "tenant_id");
        if (type == UserType.TENANT && tenant == null) {
            throw invalid("tenant users must have tenant_id");
        }
        if (type == UserType.PLATFORM && tenant != null) {
            throw invalid("platform users must not have tenant_id");
        }
        return new HrmsPrincipal(
                user,
                type,
                tenant,
                uuid(jwt.getClaimAsString("employee_id"), "employee_id"),
                jwt.getClaimAsString("name"),
                strings(jwt.getClaim("roles")),
                strings(jwt.getClaim("perms")));
    }

    private static UserType userType(String raw) {
        if (raw == null) {
            return UserType.TENANT;
        }
        try {
            return UserType.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw invalid("unknown user_type");
        }
    }

    private static UUID uuid(String raw, String claim) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            throw invalid(claim + " must be a UUID");
        }
    }

    private static Set<String> strings(Object claim) {
        Set<String> result = new HashSet<>();
        if (claim instanceof Collection<?> values) {
            values.forEach(v -> {
                if (v != null) {
                    result.add(v.toString());
                }
            });
        } else if (claim instanceof String s && !s.isBlank()) {
            result.addAll(List.of(s.trim().split("\\s+")));
        }
        return result;
    }

    private static InvalidBearerTokenException invalid(String reason) {
        return new InvalidBearerTokenException("Invalid token: " + reason);
    }
}
