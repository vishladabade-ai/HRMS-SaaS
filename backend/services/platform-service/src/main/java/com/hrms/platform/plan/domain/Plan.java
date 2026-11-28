package com.hrms.platform.plan.domain;

import com.hrms.common.audit.AuditedEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

/**
 * A sellable package of modules and limits (FRD 01 PLT-012). Plans are versioned: a change is a new
 * version, so existing subscriptions keep what they bought (PLT-013).
 */
@Entity
@Table(name = "plan")
public class Plan extends AuditedEntity {

    @Column(nullable = false, length = 40, updatable = false)
    private String code;

    @Column(name = "plan_version", nullable = false, updatable = false)
    private int planVersion;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_model", nullable = false, length = 20)
    private PricingModel pricingModel;

    @Column(name = "price_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal priceAmount;

    @Column(nullable = false, length = 3, columnDefinition = "CHAR(3)")
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_period", nullable = false, length = 10)
    private BillingPeriod billingPeriod;

    @Column(nullable = false)
    private boolean trial;

    @Column(name = "trial_days")
    private Integer trialDays;

    @Column(name = "max_employees")
    private Integer maxEmployees;

    @Column(name = "max_users")
    private Integer maxUsers;

    @Column(name = "max_storage_gb")
    private Integer maxStorageGb;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private PlanStatus status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "plan_module", joinColumns = @JoinColumn(name = "plan_id"))
    @Column(name = "module_code", length = 40)
    private Set<String> modules = new HashSet<>();

    protected Plan() {}

    /** Commercial terms of a plan version. */
    public record Terms(
            String name,
            String description,
            PricingModel pricingModel,
            BigDecimal priceAmount,
            String currency,
            BillingPeriod billingPeriod,
            Integer trialDays,
            Limits limits) {}

    /** Null means unlimited. */
    public record Limits(Integer maxEmployees, Integer maxUsers, Integer maxStorageGb) {}

    public static Plan draft(String code, int planVersion, Terms terms, Set<String> modules) {
        Plan plan = new Plan();
        plan.code = code;
        plan.planVersion = planVersion;
        plan.name = terms.name();
        plan.description = terms.description();
        plan.pricingModel = terms.pricingModel();
        plan.priceAmount = terms.priceAmount();
        plan.currency = terms.currency();
        plan.billingPeriod = terms.billingPeriod();
        plan.trial = terms.trialDays() != null;
        plan.trialDays = terms.trialDays();
        plan.maxEmployees = terms.limits().maxEmployees();
        plan.maxUsers = terms.limits().maxUsers();
        plan.maxStorageGb = terms.limits().maxStorageGb();
        plan.modules = new HashSet<>(modules);
        plan.status = PlanStatus.DRAFT;
        return plan;
    }

    public boolean canBePublished() {
        return status == PlanStatus.DRAFT;
    }

    public void publish() {
        status = PlanStatus.PUBLISHED;
    }

    public void retire() {
        status = PlanStatus.RETIRED;
    }

    public boolean isSellable() {
        return status == PlanStatus.PUBLISHED;
    }

    public String getCode() {
        return code;
    }

    public int getPlanVersion() {
        return planVersion;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public PricingModel getPricingModel() {
        return pricingModel;
    }

    public BigDecimal getPriceAmount() {
        return priceAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public BillingPeriod getBillingPeriod() {
        return billingPeriod;
    }

    public boolean isTrial() {
        return trial;
    }

    public Integer getTrialDays() {
        return trialDays;
    }

    public Limits getLimits() {
        return new Limits(maxEmployees, maxUsers, maxStorageGb);
    }

    public PlanStatus getStatus() {
        return status;
    }

    public Set<String> getModules() {
        return new TreeSet<>(modules);
    }
}
