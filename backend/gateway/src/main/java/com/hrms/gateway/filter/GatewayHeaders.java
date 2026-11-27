package com.hrms.gateway.filter;

/** Header names shared with the services (common-web, common-tenant, common-audit). */
public final class GatewayHeaders {

    public static final String CORRELATION_ID = "X-Correlation-Id";
    public static final String TENANT_ID = "X-Tenant-Id";
    public static final String USER_ID = "X-User-Id";

    /** Exchange attribute holding the correlation id, for logging and error bodies. */
    public static final String CORRELATION_ATTR = "hrms.correlationId";

    private GatewayHeaders() {}
}
