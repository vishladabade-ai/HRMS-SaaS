package com.hrms.identity.account.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Not tenant-scoped (login is cross-tenant). Every method used by tenant-facing APIs must take the
 * tenant id explicitly, as {@link #findAllByTenantId} does.
 */
public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByEmail(String normalizedEmail);

    boolean existsByUserType(UserType type);

    List<UserAccount> findAllByTenantId(UUID tenantId);
}
