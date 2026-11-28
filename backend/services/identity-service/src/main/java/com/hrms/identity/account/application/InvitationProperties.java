package com.hrms.identity.account.application;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code hrms.identity.invitations.*}
 *
 * @param ttl how long an invitation link works (FRD 03: 72 hours)
 * @param acceptUrl the set-password page on identity-service; the token is appended as {@code ?token=}
 * @param appUrl where the user goes after setting a password (the web app, which then signs them in)
 */
@ConfigurationProperties("hrms.identity.invitations")
public record InvitationProperties(
        @DefaultValue("72h") Duration ttl,
        @DefaultValue("http://localhost:8083/invite") URI acceptUrl,
        @DefaultValue("http://localhost:5173/") URI appUrl) {}
