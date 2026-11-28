package com.hrms.identity.authserver.infrastructure;

import com.hrms.common.tenant.TenantSafeNativeQuery;
import com.hrms.identity.account.application.AccountService;
import com.hrms.identity.account.application.AccountService.TokenClaims;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.InMemoryRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configurers.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * OAuth 2.1 / OIDC authorization server (ADR 0009). Three security chains in this service:
 * <ol>
 *   <li>{@code @Order(1)} protocol endpoints: /oauth2/authorize, /oauth2/token, /oauth2/jwks,
 *       /.well-known/*, /userinfo, /connect/logout;</li>
 *   <li>{@code @Order(2)} the login form ({@link LoginConfig});</li>
 *   <li>common-security's stateless JWT chain for everything else (/api/**).</li>
 * </ol>
 */
@Configuration(proxyBeanMethods = false)
@TenantSafeNativeQuery(
        reason = "Spring Authorization Server's JDBC services use oauth2_authorization*, which are not tenant tables")
public class AuthorizationServerConfig {

    @Bean
    @Order(1)
    public SecurityFilterChain authorizationServerChain(HttpSecurity http, CorsConfigurationSource identityCors)
            throws Exception {
        OAuth2AuthorizationServerConfigurer server = OAuth2AuthorizationServerConfigurer.authorizationServer();
        http.securityMatcher(server.getEndpointsMatcher())
                .with(server, s -> s.oidc(Customizer.withDefaults()))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .cors(c -> c.configurationSource(identityCors))
                .exceptionHandling(e -> e.defaultAuthenticationEntryPointFor(
                        new LoginUrlAuthenticationEntryPoint("/login"),
                        new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
                .oauth2ResourceServer(rs -> rs.jwt(Customizer.withDefaults())); // for /userinfo
        return http.build();
    }

    @Bean
    public AuthorizationServerSettings authorizationServerSettings(IdentityProperties props) {
        return AuthorizationServerSettings.builder().issuer(props.issuer()).build();
    }

    @Bean
    public JWKSource<SecurityContext> jwkSource(IdentityProperties props) {
        RSAKey key = SigningKeys.load(props.signingKey());
        return new ImmutableJWKSet<>(new JWKSet(key));
    }

    /** Validates tokens for /userinfo and this service's own /api/** (common-security uses this bean). */
    @Bean
    public JwtDecoder jwtDecoder(JWKSource<SecurityContext> jwkSource, IdentityProperties props) {
        NimbusJwtDecoder decoder = (NimbusJwtDecoder) OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkSource);
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(props.issuer()));
        return decoder;
    }

    /**
     * Browser and mobile apps: public clients, so authorization code + PKCE, no client secret. The id
     * is the client id, kept stable because stored authorizations reference it.
     */
    @Bean
    public RegisteredClientRepository registeredClients(IdentityProperties props) {
        List<RegisteredClient> clients = props.clients().stream()
                .map(c -> RegisteredClient.withId(c.clientId())
                        .clientId(c.clientId())
                        .clientName(c.name() == null ? c.clientId() : c.name())
                        .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                        .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                        .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                        .redirectUris(uris -> uris.addAll(c.redirectUris()))
                        .postLogoutRedirectUris(uris -> uris.addAll(
                                c.postLogoutRedirectUris() == null ? List.of() : c.postLogoutRedirectUris()))
                        .scope(OidcScopes.OPENID)
                        .scope(OidcScopes.PROFILE)
                        .scope(OidcScopes.EMAIL)
                        .clientSettings(ClientSettings.builder()
                                .requireProofKey(true)
                                .requireAuthorizationConsent(false)
                                .build())
                        .tokenSettings(TokenSettings.builder()
                                .accessTokenTimeToLive(props.accessTokenTtl())
                                .reuseRefreshTokens(false)
                                .build())
                        .build())
                .toList();
        if (clients.isEmpty()) {
            throw new IllegalStateException("Configure at least one client under hrms.identity.clients");
        }
        return new InMemoryRegisteredClientRepository(clients);
    }

    @Bean
    public OAuth2AuthorizationService authorizationService(JdbcTemplate jdbc, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationService(jdbc, clients);
    }

    @Bean
    public OAuth2AuthorizationConsentService authorizationConsentService(
            JdbcTemplate jdbc, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationConsentService(jdbc, clients);
    }

    /** Puts the ADR 0009 claims into access tokens, and name/email into ID tokens. */
    @Bean
    public OAuth2TokenCustomizer<JwtEncodingContext> hrmsClaims(AccountService accounts) {
        return ctx -> {
            UUID userId = userIdOf(ctx.getPrincipal());
            if (userId == null) {
                return; // not a user (e.g. a future client_credentials service token)
            }
            TokenClaims c = accounts.claimsFor(userId);
            if (OAuth2TokenType.ACCESS_TOKEN.equals(ctx.getTokenType())) {
                ctx.getClaims().claim("user_type", c.userType()).claim("name", c.name());
                if (c.tenantId() != null) {
                    ctx.getClaims().claim("tenant_id", c.tenantId().toString());
                }
                if (c.employeeId() != null) {
                    ctx.getClaims().claim("employee_id", c.employeeId().toString());
                }
                // ArrayList, not List.copyOf: the stored authorization is read back through Spring
                // Security's Jackson allowlist (logout, refresh), which rejects JDK immutable lists.
                ctx.getClaims()
                        .claim("roles", new ArrayList<>(c.roles()))
                        .claim("perms", new ArrayList<>(c.permissions()));
            } else if (OidcParameterNames.ID_TOKEN.equals(ctx.getTokenType().getValue())) {
                ctx.getClaims().claim("name", c.name()).claim("email", c.email());
            }
        };
    }

    @Bean
    public CorsConfigurationSource identityCors(IdentityProperties props) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(props.allowedOrigins());
        cors.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/oauth2/**", cors);
        source.registerCorsConfiguration("/userinfo", cors);
        source.registerCorsConfiguration("/.well-known/**", cors);
        return source;
    }

    private static UUID userIdOf(Authentication principal) {
        if (principal == null) {
            return null;
        }
        try {
            return UUID.fromString(principal.getName());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
