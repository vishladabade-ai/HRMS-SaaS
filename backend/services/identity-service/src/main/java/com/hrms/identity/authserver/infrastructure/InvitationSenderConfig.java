package com.hrms.identity.authserver.infrastructure;

import com.hrms.identity.account.application.InvitationSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Until the notification service exists (Sprint 5), invitations cannot be emailed. Exactly one
 * sender is active, chosen by {@code hrms.identity.invitations.log-links}.
 *
 * <ul>
 *   <li>{@code hrms.identity.invitations.log-links=true} (local development only): the link is
 *       written to the log so a developer can open it. The link is a credential, so this must never
 *       be enabled in shared environments.</li>
 *   <li>Otherwise nothing is sent and a warning says so; the invitation can be resent later.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class InvitationSenderConfig {

    private static final Logger log = LoggerFactory.getLogger(InvitationSenderConfig.class);

    @Bean
    @ConditionalOnProperty(name = "hrms.identity.invitations.log-links", havingValue = "true")
    InvitationSender loggingInvitationSender() {
        log.warn("hrms.identity.invitations.log-links=true: invitation links are logged. Local development only.");
        return (invitee, link, expiresAt) ->
                log.info("DEV ONLY - invitation for {} (valid until {}): {}", invitee.email(), expiresAt, link);
    }

    @Bean
    @ConditionalOnProperty(name = "hrms.identity.invitations.log-links", havingValue = "false", matchIfMissing = true)
    InvitationSender undeliveredInvitationSender() {
        return (invitee, link, expiresAt) ->
                log.warn("No email delivery configured: an invitation was created but not sent; resend it later");
    }
}
