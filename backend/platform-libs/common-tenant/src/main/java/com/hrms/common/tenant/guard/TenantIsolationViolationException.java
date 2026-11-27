package com.hrms.common.tenant.guard;

/** SQL touching a tenant table had no tenant_id predicate. This is a bug, never a client error. */
public class TenantIsolationViolationException extends RuntimeException {

    public TenantIsolationViolationException(String message) {
        super(message);
    }
}
