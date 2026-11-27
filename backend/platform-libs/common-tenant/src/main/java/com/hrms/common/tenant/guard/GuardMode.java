package com.hrms.common.tenant.guard;

/** What the tenant guard does when it finds unscoped SQL. */
public enum GuardMode {
    /** Throw {@link TenantIsolationViolationException}: dev, test, CI (default). */
    ENFORCE,
    /** Log at ERROR (alertable) and let the statement run: production fallback only. */
    LOG,
    /** No checks. Only for services with no tenant tables. */
    OFF
}
