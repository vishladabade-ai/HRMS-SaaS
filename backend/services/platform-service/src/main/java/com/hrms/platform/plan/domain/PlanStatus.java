package com.hrms.platform.plan.domain;

public enum PlanStatus {
    /** Being prepared; cannot be sold. */
    DRAFT,
    /** Can be assigned to new tenants. */
    PUBLISHED,
    /** No new tenants; existing subscriptions keep it until renewal (PLT-013). */
    RETIRED
}
