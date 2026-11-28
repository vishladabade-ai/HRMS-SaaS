package com.hrms.identity.account.application;

import com.hrms.common.events.EventPublisher;
import com.hrms.common.web.error.Exceptions.BusinessRuleException;
import com.hrms.common.web.error.Exceptions.ConflictException;
import com.hrms.common.web.error.Exceptions.NotFoundException;
import com.hrms.common.web.error.ApiFieldError;
import com.hrms.identity.account.domain.PasswordPolicy;
import com.hrms.identity.account.domain.UserAccount;
import com.hrms.identity.account.domain.UserAccountRepository;
import com.hrms.identity.account.domain.UserInvitation;
import com.hrms.identity.account.domain.UserInvitationRepository;
import com.hrms.identity.account.domain.UserStatus;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Invitations let an INVITED user set their first password through a one-time link (FRD 03).
 *
 * <ul>
 *   <li>The token is 256 random bits; only its SHA-256 is stored.</li>
 *   <li>A new invitation replaces the user's earlier unused ones.</li>
 *   <li>Every failure on the public page reads the same ("expired or already used"), so the page
 *       reveals nothing about which tokens or accounts exist.</li>
 * </ul>
 */
@Service
public class InvitationService {

    private static final Logger log = LoggerFactory.getLogger(InvitationService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    public static final String USER_NOT_INVITED = "USER_NOT_INVITED";
    public static final String WEAK_PASSWORD = "WEAK_PASSWORD";
    public static final String INVITED_EVENT = "identity.user.invited.v1";
    public static final String ACTIVATED_EVENT = "identity.user.activated.v1";

    private final UserAccountRepository users;
    private final UserInvitationRepository invitations;
    private final InvitationSender sender;
    private final PasswordEncoder passwords;
    private final EventPublisher events;
    private final InvitationProperties props;
    private final Clock clock;

    public InvitationService(
            UserAccountRepository users,
            UserInvitationRepository invitations,
            InvitationSender sender,
            PasswordEncoder passwords,
            EventPublisher events,
            InvitationProperties props,
            Clock clock) {
        this.users = users;
        this.invitations = invitations;
        this.sender = sender;
        this.passwords = passwords;
        this.events = events;
        this.props = props;
        this.clock = clock;
    }

    /** Who resends: a platform user for any tenant, a tenant user only inside their own tenant. */
    public record Caller(UUID userId, boolean platformUser, UUID tenantId) {}

    public record InvitationSent(UUID userId, String email, Instant expiresAt) {}

    /** What the set-password page may show about a valid invitation. */
    public record InvitationPreview(String email, String name, Instant expiresAt) {}

    /** Thrown for any unusable link: unknown, expired, replaced, already used, or user not invited. */
    public static class InvalidInvitationException extends RuntimeException {
        InvalidInvitationException() {
            super("Invitation link is not valid");
        }
    }

    /** Invites a freshly created user; joins the caller's transaction. */
    @Transactional
    public InvitationSent issue(UserAccount user, boolean firstAdminOfTenant) {
        if (user.getStatus() != UserStatus.INVITED) {
            throw new ConflictException(USER_NOT_INVITED, "This user has already accepted an invitation");
        }
        Instant now = Instant.now(clock);
        invitations.findAllByUserIdAndAcceptedAtIsNullAndRevokedAtIsNull(user.getId()).forEach(i -> i.revoke(now));

        String token = newToken();
        UserInvitation invitation =
                invitations.save(new UserInvitation(user.getId(), sha256(token), now.plus(props.ttl())));
        events.publish(
                INVITED_EVENT,
                "user/" + user.getId(),
                Map.of("userId", user.getId(), "expiresAt", invitation.getExpiresAt().toString()),
                user.getTenantId());

        URI link = UriComponentsBuilder.fromUri(props.acceptUrl())
                .queryParam("token", token)
                .build()
                .toUri();
        var invitee = new InvitationSender.Invitee(user.getEmail(), user.getName(), firstAdminOfTenant);
        afterCommit(() -> sender.send(invitee, link, invitation.getExpiresAt()));
        log.info("Invitation for user {} created, valid until {}", user.getId(), invitation.getExpiresAt());
        return new InvitationSent(user.getId(), user.getEmail(), invitation.getExpiresAt());
    }

    /** Sends a new link to someone who has not set a password yet (old links stop working). */
    @Transactional
    public InvitationSent resend(String email, Caller caller) {
        UserAccount user = users.findByEmail(UserAccount.normalizeEmail(email))
                .filter(u -> caller.platformUser() || (caller.tenantId() != null && caller.tenantId().equals(u.getTenantId())))
                // Same answer for "no such email" and "someone else's tenant": no account discovery.
                .orElseThrow(() -> new NotFoundException("USER_NOT_FOUND", "No user with this email"));
        return issue(user, false);
    }

    /** For the set-password page: shows whose invitation it is, or fails if the link cannot be used. */
    @Transactional(readOnly = true)
    public InvitationPreview preview(String token) {
        UsableInvitation u = usable(token);
        return new InvitationPreview(u.user().getEmail(), u.user().getName(), u.invitation().getExpiresAt());
    }

    /**
     * Sets the first password and activates the account; the link stops working. Returns the user's
     * email (the login name) so the page can sign them in.
     */
    @Transactional
    public String accept(String token, String password) {
        UsableInvitation u = usable(token);
        UserAccount user = u.user();
        List<String> problems = PasswordPolicy.violations(password, user.getEmail(), user.getName());
        if (!problems.isEmpty()) {
            throw new BusinessRuleException(
                    WEAK_PASSWORD,
                    String.join(" ", problems),
                    problems.stream().map(p -> new ApiFieldError("password", WEAK_PASSWORD, p)).toList());
        }
        Instant now = Instant.now(clock);
        u.invitation().accept(now);
        user.activateWithPassword(passwords.encode(password));
        events.publish(ACTIVATED_EVENT, "user/" + user.getId(), Map.of("userId", user.getId()), user.getTenantId());
        log.info("User {} accepted their invitation", user.getId());
        return user.getEmail();
    }

    private record UsableInvitation(UserInvitation invitation, UserAccount user) {}

    private UsableInvitation usable(String token) {
        if (token == null || token.length() < 32 || token.length() > 128) {
            throw new InvalidInvitationException();
        }
        Instant now = Instant.now(clock);
        Optional<UsableInvitation> found = invitations
                .findByTokenHash(sha256(token))
                .filter(i -> i.isUsable(now))
                .flatMap(i -> users.findById(i.getUserId())
                        .filter(user -> user.getStatus() == UserStatus.INVITED)
                        .map(user -> new UsableInvitation(i, user)));
        return found.orElseThrow(InvalidInvitationException::new);
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }

    private static void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    action.run();
                } catch (RuntimeException e) {
                    // The invitation exists; an admin can resend. Never fail the committed work.
                    log.error("Invitation could not be sent; it can be resent", e);
                }
            }
        });
    }
}
