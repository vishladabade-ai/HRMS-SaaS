package com.hrms.platform.plan.application;

import com.hrms.platform.plan.domain.Plan;

/** Plan limits for API responses; null means unlimited. */
public record LimitsView(Integer maxEmployees, Integer maxUsers, Integer maxStorageGb) {

    public static LimitsView of(Plan.Limits limits) {
        return new LimitsView(limits.maxEmployees(), limits.maxUsers(), limits.maxStorageGb());
    }
}
