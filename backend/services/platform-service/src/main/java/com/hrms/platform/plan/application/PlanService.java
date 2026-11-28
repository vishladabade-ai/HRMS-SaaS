package com.hrms.platform.plan.application;

import com.hrms.common.web.error.ApiFieldError;
import com.hrms.common.web.error.ErrorCodes;
import com.hrms.common.web.error.Exceptions.BadRequestException;
import com.hrms.common.web.error.Exceptions.BusinessRuleException;
import com.hrms.common.web.error.Exceptions.ConflictException;
import com.hrms.common.web.error.Exceptions.NotFoundException;
import com.hrms.common.web.money.Money;
import com.hrms.platform.catalog.domain.DependencyGraph;
import com.hrms.platform.catalog.domain.ModuleRepository;
import com.hrms.platform.plan.domain.BillingPeriod;
import com.hrms.platform.plan.domain.Plan;
import com.hrms.platform.plan.domain.PlanRepository;
import com.hrms.platform.plan.domain.PlanStatus;
import com.hrms.platform.plan.domain.PricingModel;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Plan catalogue (FRD 01 §3.2). */
@Service
public class PlanService {

    public static final String MISSING_MODULE_DEPENDENCIES = "MISSING_MODULE_DEPENDENCIES";
    public static final String MODULE_NOT_ASSIGNABLE = "MODULE_NOT_ASSIGNABLE";
    public static final String PLAN_NOT_PUBLISHABLE = "PLAN_NOT_PUBLISHABLE";

    private static final Logger log = LoggerFactory.getLogger(PlanService.class);

    private final PlanRepository plans;
    private final ModuleRepository modules;

    public PlanService(PlanRepository plans, ModuleRepository modules) {
        this.plans = plans;
        this.modules = modules;
    }

    @Transactional(readOnly = true)
    public List<PlanView> list() {
        DependencyGraph graph = DependencyGraph.of(modules.findAll());
        return plans.findAllByOrderByCodeAscPlanVersionDesc().stream()
                .map(p -> view(p, graph))
                .toList();
    }

    @Transactional(readOnly = true)
    public PlanView get(UUID id) {
        return view(load(id), DependencyGraph.of(modules.findAll()));
    }

    /** New plan, or a new version of an existing code. Always starts as DRAFT. */
    @Transactional
    public PlanView create(CreatePlanCommand cmd) {
        DependencyGraph graph = DependencyGraph.of(modules.findAll());
        validateModules(cmd.modules(), graph);
        int version = plans.latestVersion(cmd.code()) + 1;
        Plan plan = plans.save(Plan.draft(cmd.code(), version, cmd.terms(), cmd.modules()));
        log.info("Plan {} v{} created as DRAFT", plan.getCode(), version);
        return view(plan, graph);
    }

    @Transactional
    public PlanView publish(UUID id) {
        Plan plan = load(id);
        if (!plan.canBePublished()) {
            throw new ConflictException(
                    PLAN_NOT_PUBLISHABLE, "Only DRAFT plans can be published (plan is " + plan.getStatus() + ")");
        }
        // Earlier published versions of the same code stop being sold (PLT-013: existing subscriptions keep them).
        plans.findFirstByCodeAndStatusOrderByPlanVersionDesc(plan.getCode(), PlanStatus.PUBLISHED)
                .ifPresent(Plan::retire);
        plan.publish();
        log.info("Plan {} v{} published", plan.getCode(), plan.getPlanVersion());
        return view(plan, DependencyGraph.of(modules.findAll()));
    }

    private void validateModules(Set<String> selected, DependencyGraph graph) {
        List<ApiFieldError> unknown = new TreeSet<>(selected)
                .stream()
                        .filter(c -> !graph.contains(c))
                        .map(c -> new ApiFieldError("modules", "UNKNOWN_MODULE", "unknown module '" + c + "'"))
                        .toList();
        if (!unknown.isEmpty()) {
            throw new BadRequestException(ErrorCodes.VALIDATION_FAILED, "Unknown modules", unknown);
        }
        List<String> notAssignable = new TreeSet<>(selected)
                .stream().filter(c -> !graph.isAssignable(c)).toList();
        if (!notAssignable.isEmpty()) {
            throw new BusinessRuleException(
                    MODULE_NOT_ASSIGNABLE, "These modules cannot be part of a plan: " + notAssignable);
        }
        Map<String, Set<String>> missing = graph.missingDependencies(selected);
        if (!missing.isEmpty()) {
            List<ApiFieldError> details = missing.entrySet().stream()
                    .map(e -> new ApiFieldError("modules", "MISSING_DEPENDENCY", e.getKey() + " needs " + e.getValue()))
                    .toList();
            throw new BusinessRuleException(
                    MISSING_MODULE_DEPENDENCIES, "Some modules are missing what they depend on", details);
        }
    }

    private Plan load(UUID id) {
        return plans.findById(id).orElseThrow(() -> NotFoundException.of("Plan"));
    }

    static PlanView view(Plan p, DependencyGraph graph) {
        return new PlanView(
                p.getId(),
                p.getCode(),
                p.getPlanVersion(),
                p.getName(),
                p.getDescription(),
                p.getPricingModel().name(),
                new Money(p.getPriceAmount(), p.getCurrency()),
                p.getBillingPeriod().name(),
                p.getTrialDays(),
                LimitsView.of(p.getLimits()),
                p.getStatus().name(),
                p.getModules(),
                graph.completeSet(p.getModules()));
    }

    /** @param trialDays null for paid plans */
    public record CreatePlanCommand(
            String code,
            String name,
            String description,
            String pricingModel,
            Money price,
            String billingPeriod,
            Integer trialDays,
            LimitsView limits,
            Set<String> modules) {

        Plan.Terms terms() {
            return new Plan.Terms(
                    name,
                    description,
                    PricingModel.valueOf(pricingModel),
                    price.amount(),
                    price.currency(),
                    BillingPeriod.valueOf(billingPeriod),
                    trialDays,
                    new Plan.Limits(limits.maxEmployees(), limits.maxUsers(), limits.maxStorageGb()));
        }
    }

    /**
     * @param modules modules chosen for the plan
     * @param entitledModules what tenants on the plan actually get: modules + dependencies + always-included
     */
    public record PlanView(
            UUID id,
            String code,
            int version,
            String name,
            String description,
            String pricingModel,
            Money price,
            String billingPeriod,
            Integer trialDays,
            LimitsView limits,
            String status,
            Set<String> modules,
            Set<String> entitledModules) {}
}
