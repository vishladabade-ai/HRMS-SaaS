package com.hrms.common.security;

import java.util.Collection;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** Spring Security authentication holding an {@link HrmsPrincipal}. */
public class HrmsAuthentication extends AbstractAuthenticationToken {

    private final HrmsPrincipal principal;
    private final transient Jwt token;

    public HrmsAuthentication(HrmsPrincipal principal, Jwt token, Collection<? extends GrantedAuthority> authorities) {
        super(authorities);
        this.principal = principal;
        this.token = token;
        setAuthenticated(true);
    }

    @Override
    public HrmsPrincipal getPrincipal() {
        return principal;
    }

    @Override
    public Jwt getCredentials() {
        return token;
    }

    @Override
    public String getName() {
        return principal.userId().toString();
    }
}
