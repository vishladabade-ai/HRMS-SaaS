package com.hrms.identity.account.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserInvitationRepository extends JpaRepository<UserInvitation, UUID> {

    Optional<UserInvitation> findByTokenHash(String tokenHash);

    /** Invitations that could still be used (not accepted, not replaced); expiry is checked by the caller. */
    List<UserInvitation> findAllByUserIdAndAcceptedAtIsNullAndRevokedAtIsNull(UUID userId);
}
