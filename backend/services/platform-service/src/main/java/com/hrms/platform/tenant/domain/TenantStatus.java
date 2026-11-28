package com.hrms.platform.tenant.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Tenant lifecycle (FRD 01 PLT-004/PLT-032):
 * <pre>
 *   TRIAL ──► ACTIVE ──► GRACE ──► READ_ONLY ──► SUSPENDED ──► CLOSED
 *     │          ▲  ◄──────┘           │             │
 *     └──────────┴────── reactivate ───┴─────────────┘
 * </pre>
 * Any open state can be suspended manually; only a suspended tenant can be closed.
 */
public enum TenantStatus {
    TRIAL,
    ACTIVE,
    GRACE,
    READ_ONLY,
    SUSPENDED,
    CLOSED;

    private static final Map<TenantStatus, Set<TenantStatus>> ALLOWED = Map.of(
            TRIAL, EnumSet.of(ACTIVE, SUSPENDED),
            ACTIVE, EnumSet.of(GRACE, SUSPENDED),
            GRACE, EnumSet.of(ACTIVE, READ_ONLY, SUSPENDED),
            READ_ONLY, EnumSet.of(ACTIVE, SUSPENDED),
            SUSPENDED, EnumSet.of(TRIAL, ACTIVE, CLOSED),
            CLOSED, EnumSet.noneOf(TenantStatus.class));

    public boolean canMoveTo(TenantStatus target) {
        return ALLOWED.get(this).contains(target);
    }

    /** Users of the tenant can log in (PLT-005). */
    public boolean allowsLogin() {
        return this != SUSPENDED && this != CLOSED;
    }

    /** Users can change data (READ_ONLY: view only). */
    public boolean allowsWrites() {
        return this == TRIAL || this == ACTIVE || this == GRACE;
    }
}
