package com.hrms.identity.account.application;

import java.net.URI;
import java.time.Instant;

/**
 * Delivers an invitation link to the person (email in production). Called only after the
 * invitation is committed, so a rolled-back invitation is never sent.
 */
public interface InvitationSender {

    /**
     * @param link contains the one-time token: a credential. Never log or store it.
     */
    void send(Invitee invitee, URI link, Instant expiresAt);

    record Invitee(String email, String name, boolean firstAdminOfTenant) {}
}
