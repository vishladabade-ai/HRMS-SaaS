package com.hrms.platform.tenant.application;

import com.hrms.common.audit.actor.ActorContext;
import com.hrms.common.events.EventPublisher;
import com.hrms.common.web.error.ErrorCodes;
import com.hrms.common.web.error.Exceptions.BusinessRuleException;
import com.hrms.common.web.error.Exceptions.ConflictException;
import com.hrms.common.web.error.Exceptions.NotFoundException;
import com.hrms.common.web.money.Money;
import com.hrms.common.web.query.PageQuery;
import com.hrms.platform.catalog.domain.DependencyGraph;
import com.hrms.platform.catalog.domain.ModuleRepository;
import com.hrms.platform.plan.application.LimitsView;
import com.hrms.platform.plan.domain.Plan;
import com.hrms.platform.plan.domain.PlanRepository;
import com.hrms.platform.plan.domain.PlanStatus;
import com.hrms.platform.tenant.application.TenantEvents.TenantCreated;
import com.hrms.platform.tenant.application.TenantEvents.TenantStatusChanged;
import com.hrms.platform.tenant.application.TenantViews.EntitlementsView;
import com.hrms.platform.tenant.application.TenantViews.PrimaryAdmin;
import com.hrms.platform.tenant.application.TenantViews.StatusChangeView;
import com.hrms.platform.tenant.application.TenantViews.SubscriptionView;
import com.hrms.platform.tenant.application.TenantViews.TenantSummary;
import com.hrms.platform.tenant.application.TenantViews.TenantView;
import com.hrms.platform.tenant.domain.SignupSource;
import com.hrms.platform.tenant.domain.Subscription;
import com.hrms.platform.tenant.domain.SubscriptionRepository;
import com.hrms.platform.tenant.domain.SubscriptionStatus;
import com.hrms.platform.tenant.domain.Tenant;
import com.hrms.platform.tenant.domain.TenantRepository;
import com.hrms.platform.tenant.domain.TenantStatus;
import com.hrms.platform.tenant.domain.TenantStatusChange;
import com.hrms.platform.tenant.domain.TenantStatusChangeRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tenant lifecycle (FRD 01 §3.1) and entitlements (§3.2). */
@Service
public class TenantService {

    public static final String TENANT_CODE_TAKEN = "TENANT_CODE_TAKEN";
    public static final String TENANT_CODE_RESERVED = "TENANT_CODE_RESERVED";
    public static final String PLAN_NOT_AVAILABLE = "PLAN_NOT_AVAILABLE";
    public static final String INVALID_STATUS_TRANSITION = "INVALID_STATUS_TRANSITION";

    /** Codes that would clash with product URLs (subdomains, routes). */
    static final Set<String> RESERVED_CODES =
            Set.of("www", "api", "app", "admin", "platform", "auth", "login", "identity", "support", "status", "mail");

    private static final Logger log = LoggerFactory.getLogger(TenantService.class);

    private final TenantRepository tenants;
    private final TenantStatusChangeRepository history;
    private final SubscriptionRepository subscriptions;
    private final PlanRepository plans;
    private final ModuleRepository modules;
    private final EventPublisher events;
    private final Clock clock;

    public TenantService(
            TenantRepository tenants,
            TenantStatusChangeRepository history,
            SubscriptionRepository subscriptions,
            PlanRepository plans,
            ModuleRepository modules,
            EventPublisher events,
            Clock clock) {
        this.tenants = tenants;
        this.history = history;
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.modules = modules;
        this.events = events;
        this.clock = clock;
    }

    /**
     * PLT-001/003: creates the tenant, its first subscription and status history in one transaction,
     * and publishes {@code platform.tenant.created.v1} in the same transaction.
     */
    @Transactional
    public TenantView register(RegisterTenantCommand cmd) {
        String code = Tenant.normalizeCode(cmd.code());
        if (RESERVED_CODES.contains(code)) {
            throw new BusinessRuleException(TENANT_CODE_RESERVED, "'" + code + "' is reserved; choose another code");
        }
        if (tenants.existsByCode(code)) {
            throw new ConflictException(TENANT_CODE_TAKEN, "Tenant code '" + code + "' is already in use");
        }
        Plan plan = plans.findFirstByCodeAndStatusOrderByPlanVersionDesc(cmd.planCode(), PlanStatus.PUBLISHED)
                .orElseThrow(() -> new BusinessRuleException(
                        PLAN_NOT_AVAILABLE, "Plan '" + cmd.planCode() + "' is not available"));

        Tenant tenant = Tenant.register(
                new Tenant.Registration(
                        code,
                        cmd.name(),
                        cmd.legalName(),
                        cmd.country(),
                        cmd.region(),
                        cmd.adminEmail(),
                        cmd.adminName(),
                        cmd.companyDomain(),
                        SignupSource.ADMIN),
                plan.isTrial());
        try {
            tenant = tenants.saveAndFlush(tenant);
        } catch (DataIntegrityViolationException e) {
            // Lost a race with a concurrent registration of the same code (unique key ux_tenant_code)
            throw new ConflictException(TENANT_CODE_TAKEN, "Tenant code '" + code + "' is already in use");
        }
        Subscription subscription = subscriptions.save(Subscription.start(tenant.getId(), plan, today()));
        recordStatus(tenant, null, tenant.getStatus(), "Tenant registered on plan " + plan.getCode());
        events.publish(
                TenantEvents.TENANT_CREATED,
                "tenant/" + tenant.getId(),
                new TenantCreated(
                        tenant.getId(),
                        tenant.getCode(),
                        tenant.getName(),
                        tenant.getStatus().name(),
                        plan.getCode(),
                        tenant.getPrimaryAdminEmail(),
                        tenant.getPrimaryAdminName()),
                tenant.getId());
        log.info(
                "Tenant {} ({}) registered on plan {} as {}", tenant.getId(), code, plan.getCode(), tenant.getStatus());
        return view(tenant, Optional.of(subscription), plan);
    }

    @Transactional(readOnly = true)
    public Page<TenantSummary> list(PageQuery query) {
        Sort sort = query.toPageable().getSort().and(Sort.by("id")); // stable order across pages
        PageRequest page = PageRequest.of(query.page(), query.size(), sort);
        return tenants.findAll(TenantSpecifications.from(query), page)
                .map(t -> new TenantSummary(
                        t.getId(),
                        t.getCode(),
                        t.getName(),
                        t.getCountry(),
                        t.getStatus().name(),
                        t.getSignupSource().name(),
                        t.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public TenantView get(UUID id) {
        Tenant tenant = load(id);
        Optional<Subscription> current = currentSubscription(id);
        return view(
                tenant,
                current,
                current.flatMap(s -> plans.findById(s.getPlanId())).orElse(null));
    }

    /** Name changes; {@code expectedVersion} prevents overwriting someone else's edit (409 VERSION_CONFLICT). */
    @Transactional
    public TenantView update(UUID id, long expectedVersion, String name, String legalName) {
        Tenant tenant = load(id);
        if (tenant.getVersion() != expectedVersion) {
            throw new ConflictException(
                    ErrorCodes.VERSION_CONFLICT, "The tenant was changed by someone else; reload and retry");
        }
        tenant.rename(name, legalName);
        tenants.flush(); // bumps the version now, so the response carries the new one
        return get(id);
    }

    /** PLT-004: suspension blocks logins (PLT-005); a reason is mandatory and recorded. */
    @Transactional
    public TenantView suspend(UUID id, String reason) {
        return changeStatus(load(id), TenantStatus.SUSPENDED, reason);
    }

    /** Back to TRIAL if the trial is still running, otherwise ACTIVE. */
    @Transactional
    public TenantView reactivate(UUID id, String reason) {
        Tenant tenant = load(id);
        if (tenant.getStatus() != TenantStatus.SUSPENDED) {
            throw new ConflictException(INVALID_STATUS_TRANSITION, "Only suspended tenants can be reactivated");
        }
        boolean inTrial = currentSubscription(id)
                .map(s -> s.getStatus() == SubscriptionStatus.TRIALING
                        && s.getPeriodEnd().isAfter(today()))
                .orElse(false);
        return changeStatus(tenant, inTrial ? TenantStatus.TRIAL : TenantStatus.ACTIVE, reason);
    }

    @Transactional(readOnly = true)
    public EntitlementsView entitlements(UUID id) {
        Tenant tenant = load(id);
        DependencyGraph graph = DependencyGraph.of(modules.findAll());
        Optional<Plan> plan = currentSubscription(id).flatMap(s -> plans.findById(s.getPlanId()));
        return new EntitlementsView(
                tenant.getId(),
                tenant.getStatus().name(),
                tenant.getStatus().allowsLogin(),
                tenant.getStatus().allowsWrites(),
                plan.map(Plan::getCode).orElse(null),
                plan.map(Plan::getPlanVersion).orElse(null),
                graph.completeSet(plan.map(Plan::getModules).orElse(Set.of())),
                plan.map(p -> LimitsView.of(p.getLimits())).orElse(new LimitsView(0, 0, 0)));
    }

    @Transactional(readOnly = true)
    public List<StatusChangeView> statusHistory(UUID id) {
        load(id);
        return history.findByTenantIdOrderByChangedAtDesc(id).stream()
                .map(h -> new StatusChangeView(
                        h.getFromStatus() == null ? null : h.getFromStatus().name(),
                        h.getToStatus().name(),
                        h.getReason(),
                        h.getChangedAt(),
                        h.getChangedBy()))
                .toList();
    }

    private TenantView changeStatus(Tenant tenant, TenantStatus target, String reason) {
        if (!tenant.getStatus().canMoveTo(target)) {
            throw new ConflictException(
                    INVALID_STATUS_TRANSITION, "A " + tenant.getStatus() + " tenant cannot become " + target);
        }
        TenantStatus previous = tenant.moveTo(target);
        recordStatus(tenant, previous, target, reason.trim());
        events.publish(
                TenantEvents.TENANT_STATUS_CHANGED,
                "tenant/" + tenant.getId(),
                new TenantStatusChanged(
                        tenant.getId(), tenant.getCode(), previous.name(), target.name(), reason.trim()),
                tenant.getId());
        log.info("Tenant {} status {} -> {}", tenant.getId(), previous, target);
        tenants.flush();
        return get(tenant.getId());
    }

    private void recordStatus(Tenant tenant, TenantStatus from, TenantStatus to, String reason) {
        history.save(new TenantStatusChange(
                tenant.getId(), from, to, reason, Instant.now(clock), ActorContext.currentOrSystem()));
    }

    private Tenant load(UUID id) {
        return tenants.findById(id).orElseThrow(() -> NotFoundException.of("Tenant"));
    }

    private Optional<Subscription> currentSubscription(UUID tenantId) {
        return subscriptions.findFirstByTenantIdAndStatusIn(tenantId, SubscriptionStatus.CURRENT);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private static TenantView view(Tenant t, Optional<Subscription> subscription, Plan plan) {
        SubscriptionView sub = subscription
                .map(s -> new SubscriptionView(
                        s.getId(),
                        plan == null ? null : plan.getCode(),
                        plan == null ? 0 : plan.getPlanVersion(),
                        s.getStatus().name(),
                        s.getPeriodStart(),
                        s.getPeriodEnd(),
                        new Money(s.getPriceAmount(), s.getCurrency())))
                .orElse(null);
        return new TenantView(
                t.getId(),
                t.getCode(),
                t.getName(),
                t.getLegalName(),
                t.getCountry(),
                t.getRegion(),
                t.getStatus().name(),
                new PrimaryAdmin(t.getPrimaryAdminEmail(), t.getPrimaryAdminName()),
                t.getCompanyDomain(),
                t.getSignupSource().name(),
                sub,
                t.getCreatedAt(),
                t.getVersion());
    }

    public record RegisterTenantCommand(
            String code,
            String name,
            String legalName,
            String country,
            String region,
            String planCode,
            String adminEmail,
            String adminName,
            String companyDomain) {}
}
