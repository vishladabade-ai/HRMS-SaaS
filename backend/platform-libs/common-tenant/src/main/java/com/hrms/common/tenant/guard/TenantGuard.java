package com.hrms.common.tenant.guard;

import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Explicit, logged escape hatch for platform-wide maintenance that must read across tenants
 * (e.g. the nightly integrity job). Hibernate's tenant filter still applies to entity queries; this
 * only lets reviewed native SQL through the statement guard.
 */
public final class TenantGuard {

    private static final Logger log = LoggerFactory.getLogger(TenantGuard.class);
    private static final ThreadLocal<Integer> BYPASS_DEPTH = ThreadLocal.withInitial(() -> 0);

    private TenantGuard() {}

    public static <T> T unscoped(String reason, Supplier<T> work) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required for unscoped SQL");
        }
        log.warn("Tenant guard bypassed: {}", reason);
        BYPASS_DEPTH.set(BYPASS_DEPTH.get() + 1);
        try {
            return work.get();
        } finally {
            int depth = BYPASS_DEPTH.get() - 1;
            if (depth == 0) {
                BYPASS_DEPTH.remove();
            } else {
                BYPASS_DEPTH.set(depth);
            }
        }
    }

    static boolean isBypassed() {
        return BYPASS_DEPTH.get() > 0;
    }
}
