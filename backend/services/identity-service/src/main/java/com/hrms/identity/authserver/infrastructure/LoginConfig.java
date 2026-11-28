package com.hrms.identity.authserver.infrastructure;

import com.hrms.identity.account.application.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;

/**
 * The login form (Spring Security's built-in page for now; an HRMS-branded page comes with the
 * frontend login story). Users sign in with email + password; the authenticated principal's name is
 * the user id, which becomes the token's {@code sub}.
 */
@Configuration(proxyBeanMethods = false)
public class LoginConfig {

    @Bean
    @Order(2)
    public SecurityFilterChain loginChain(HttpSecurity http, AccountService accounts, IdentityProperties props)
            throws Exception {
        SavedRequestAwareAuthenticationSuccessHandler continueToApp =
                new SavedRequestAwareAuthenticationSuccessHandler();
        SimpleUrlAuthenticationFailureHandler backToForm = new SimpleUrlAuthenticationFailureHandler("/login?error");
        IdentityProperties.Lockout lockout = props.lockout();

        // /invite: set-password page for invited users (public; the one-time token is the proof)
        http.securityMatcher("/login", "/logout", "/error", "/default-ui.css", "/invite")
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                // No loginPage(...): that would switch off the generated page; its default URL is /login.
                .formLogin(form -> form.successHandler((request, response, authentication) -> {
                            if (authentication.getPrincipal() instanceof UserDetails user) {
                                accounts.recordSuccessfulLogin(UUID.fromString(user.getUsername()));
                            }
                            continueToApp.onAuthenticationSuccess(request, response, authentication);
                        })
                        .failureHandler((request, response, exception) -> {
                            if (exception instanceof BadCredentialsException) {
                                accounts.recordFailedLogin(
                                        username(request), lockout.maxAttempts(), lockout.duration());
                            }
                            backToForm.onAuthenticationFailure(request, response, exception);
                        })
                        .permitAll());
        return http.build();
    }

    /** Email → account. Unknown emails and wrong passwords give the same error (no account enumeration). */
    @Bean
    public UserDetailsService userDetailsService(AccountService accounts) {
        return email -> accounts.findForLogin(email)
                .map(a -> User.withUsername(a.id().toString())
                        .password(a.passwordHash() == null ? "" : a.passwordHash())
                        .disabled(!a.enabled())
                        .accountLocked(a.locked())
                        .authorities(List.of())
                        .build())
                .orElseThrow(() -> new UsernameNotFoundException("No account"));
    }

    /** {bcrypt} by default; the prefix allows upgrading the algorithm later without resetting passwords. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    private static String username(HttpServletRequest request) {
        String value = request.getParameter("username");
        return value == null ? "" : value;
    }
}
