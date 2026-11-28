package com.hrms.identity.account.application;

import com.hrms.common.web.error.Exceptions.NotFoundException;
import com.hrms.identity.account.domain.TenantState;
import com.hrms.identity.account.domain.TenantStateRepository;
import com.hrms.identity.account.domain.UserAccount;
import com.hrms.identity.account.domain.UserAccountRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Account use cases needed by login, token issuing and the /me API. */
@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final UserAccountRepository users;
    private final TenantStateRepository tenantStates;
    private final Clock clock;

    public AccountService(UserAccountRepository users, TenantStateRepository tenantStates, Clock clock) {
        this.users = users;
        this.tenantStates = tenantStates;
        this.clock = clock;
    }

    /**
     * Login lookup by email (case-insensitive). Users of a SUSPENDED or CLOSED tenant are disabled
     * (FRD 01 PLT-005). A tenant without a synced status yet is not blocked.
     */
    @Transactional(readOnly = true)
    public Optional<LoginAccount> findForLogin(String email) {
        return users.findByEmail(UserAccount.normalizeEmail(email))
                .map(u -> new LoginAccount(
                        u.getId(),
                        u.getPasswordHash(),
                        u.canLogIn() && tenantAllowsLogin(u),
                        u.isLocked(Instant.now(clock))));
    }

    private boolean tenantAllowsLogin(UserAccount user) {
        return user.getTenantId() == null
                || tenantStates
                        .findById(user.getTenantId())
                        .map(TenantState::allowsLogin)
                        .orElse(true);
    }

    /** Called on every wrong password; locks the account after too many. Own transaction: a failed login rolls nothing back. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailedLogin(String email, int maxAttempts, Duration lockFor) {
        users.findByEmail(UserAccount.normalizeEmail(email)).ifPresent(u -> {
            u.recordFailedLogin(maxAttempts, lockFor, Instant.now(clock));
            if (u.isLocked(Instant.now(clock))) {
                log.warn("Account {} locked until {} after repeated failed logins", u.getId(), u.getLockedUntil());
            }
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSuccessfulLogin(UUID userId) {
        users.findById(userId).ifPresent(u -> u.recordSuccessfulLogin(Instant.now(clock)));
    }

    /** What goes into the access token (ADR 0009). */
    @Transactional(readOnly = true)
    public TokenClaims claimsFor(UUID userId) {
        UserAccount u = users.findById(userId).orElseThrow(() -> NotFoundException.of("UserAccount"));
        return new TokenClaims(
                u.getUserType().name(),
                u.getTenantId(),
                u.getEmployeeId(),
                u.getName(),
                u.getEmail(),
                u.roleCodes(),
                u.permissions());
    }

    @Transactional(readOnly = true)
    public MeView me(UUID userId) {
        UserAccount u = users.findById(userId).orElseThrow(() -> NotFoundException.of("UserAccount"));
        return new MeView(
                u.getId(),
                u.getEmail(),
                u.getName(),
                u.getUserType().name(),
                u.getTenantId(),
                u.getEmployeeId(),
                u.roleCodes(),
                u.permissions(),
                u.getLastLoginAt());
    }

    /** Minimal view for Spring Security's UserDetailsService. */
    public record LoginAccount(UUID id, String passwordHash, boolean enabled, boolean locked) {}

    public record TokenClaims(
            String userType,
            UUID tenantId,
            UUID employeeId,
            String name,
            String email,
            Set<String> roles,
            Set<String> permissions) {}

    public record MeView(
            UUID id,
            String email,
            String name,
            String userType,
            UUID tenantId,
            UUID employeeId,
            Set<String> roles,
            Set<String> permissions,
            Instant lastLoginAt) {}
}
