package com.hrms.platform.tenant.application;

import com.hrms.common.web.money.Money;
import com.hrms.platform.plan.application.LimitsView;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** Read models returned by {@link TenantService}. Never JPA entities (coding standards §5.2). */
public final class TenantViews {

    private TenantViews() {}

    public record TenantSummary(
            UUID id, String code, String name, String country, String status, String signupSource, Instant createdAt) {}

    public record PrimaryAdmin(String email, String name) {}

    public record SubscriptionView(
            UUID id,
            String planCode,
            int planVersion,
            String status,
            LocalDate periodStart,
            LocalDate periodEnd,
            Money price) {}

    /** @param version optimistic-lock version; send it back on PATCH */
    public record TenantView(
            UUID id,
            String code,
            String name,
            String legalName,
            String country,
            String region,
            String status,
            PrimaryAdmin primaryAdmin,
            String companyDomain,
            String signupSource,
            SubscriptionView subscription,
            Instant createdAt,
            long version) {}

    /**
     * What a tenant may use right now (PLT-017). Consumed by the gateway and services.
     *
     * @param modules complete module set: plan modules + dependencies + always-included
     */
    public record EntitlementsView(
            UUID tenantId,
            String tenantStatus,
            boolean loginAllowed,
            boolean writesAllowed,
            String planCode,
            Integer planVersion,
            Set<String> modules,
            LimitsView limits) {}

    public record StatusChangeView(
            String fromStatus, String toStatus, String reason, Instant changedAt, UUID changedBy) {}
}
