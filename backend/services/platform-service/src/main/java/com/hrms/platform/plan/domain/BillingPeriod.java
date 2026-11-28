package com.hrms.platform.plan.domain;

import java.time.LocalDate;

public enum BillingPeriod {
    MONTHLY,
    ANNUAL;

    /** Exclusive end of a period starting on {@code start}. */
    public LocalDate endOf(LocalDate start) {
        return this == MONTHLY ? start.plusMonths(1) : start.plusYears(1);
    }
}
