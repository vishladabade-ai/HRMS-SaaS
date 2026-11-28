package com.hrms.platform.tenant.domain;

import java.util.EnumSet;
import java.util.Set;

public enum SubscriptionStatus {
    TRIALING,
    ACTIVE,
    GRACE,
    EXPIRED,
    CANCELLED;

    /** A tenant has at most one subscription in these states (BR-1, enforced by a unique key). */
    public static final Set<SubscriptionStatus> CURRENT = EnumSet.of(TRIALING, ACTIVE, GRACE);
}
