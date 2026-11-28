package com.hrms.platform.tenant.domain;

import com.hrms.common.audit.AuditedEntity;
import com.hrms.platform.plan.domain.Plan;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** A tenant's purchase of one plan version for a period (FRD 01 PLT-031). Price is a snapshot. */
@Entity
@Table(name = "subscription")
public class Subscription extends AuditedEntity {

    @Column(name = "tenant_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID tenantId;

    @Column(name = "plan_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID planId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private SubscriptionStatus status;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    /** Exclusive. */
    @Column(name = "period_end", nullable = false)
    private LocalDate periodEnd;

    private Integer seats;

    @Column(name = "price_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal priceAmount;

    @Column(nullable = false, length = 3, columnDefinition = "CHAR(3)")
    private String currency;

    protected Subscription() {}

    /** Trial plans run for trial_days; paid plans for one billing period. */
    public static Subscription start(UUID tenantId, Plan plan, LocalDate today) {
        Subscription s = new Subscription();
        s.tenantId = tenantId;
        s.planId = plan.getId();
        s.periodStart = today;
        if (plan.isTrial()) {
            s.status = SubscriptionStatus.TRIALING;
            s.periodEnd = today.plusDays(plan.getTrialDays());
        } else {
            s.status = SubscriptionStatus.ACTIVE;
            s.periodEnd = plan.getBillingPeriod().endOf(today);
        }
        s.priceAmount = plan.getPriceAmount();
        s.currency = plan.getCurrency();
        return s;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getPlanId() {
        return planId;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

    public LocalDate getPeriodStart() {
        return periodStart;
    }

    public LocalDate getPeriodEnd() {
        return periodEnd;
    }

    public Integer getSeats() {
        return seats;
    }

    public BigDecimal getPriceAmount() {
        return priceAmount;
    }

    public String getCurrency() {
        return currency;
    }
}
