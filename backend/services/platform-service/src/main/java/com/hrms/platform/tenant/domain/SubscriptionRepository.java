package com.hrms.platform.tenant.domain;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    /** The current subscription (TRIALING, ACTIVE or GRACE); at most one exists per tenant. */
    Optional<Subscription> findFirstByTenantIdAndStatusIn(UUID tenantId, Collection<SubscriptionStatus> statuses);
}
