package com.hrms.platform.tenant.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hrms.platform.plan.domain.BillingPeriod;
import com.hrms.platform.plan.domain.Plan;
import com.hrms.platform.plan.domain.PricingModel;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TenantDomainTest {

    private static Plan plan(Integer trialDays, BillingPeriod period) {
        return Plan.draft(
                "TEST",
                1,
                new Plan.Terms(
                        "Test",
                        null,
                        PricingModel.FLAT,
                        new BigDecimal("99.00"),
                        "INR",
                        period,
                        trialDays,
                        new Plan.Limits(10, 10, 1)),
                Set.of("CORE_HR"));
    }

    @ParameterizedTest
    @CsvSource({
        "TRIAL,ACTIVE,true",
        "TRIAL,SUSPENDED,true",
        "TRIAL,GRACE,false",
        "ACTIVE,GRACE,true",
        "ACTIVE,SUSPENDED,true",
        "ACTIVE,CLOSED,false",
        "GRACE,READ_ONLY,true",
        "READ_ONLY,ACTIVE,true",
        "SUSPENDED,ACTIVE,true",
        "SUSPENDED,CLOSED,true",
        "CLOSED,ACTIVE,false",
        "CLOSED,SUSPENDED,false",
    })
    void statusTransitions(TenantStatus from, TenantStatus to, boolean allowed) {
        assertThat(from.canMoveTo(to)).isEqualTo(allowed);
    }

    @Test
    void accessFlagsFollowStatus() {
        assertThat(TenantStatus.READ_ONLY.allowsLogin()).isTrue();
        assertThat(TenantStatus.READ_ONLY.allowsWrites()).isFalse();
        assertThat(TenantStatus.SUSPENDED.allowsLogin()).isFalse();
        assertThat(TenantStatus.TRIAL.allowsWrites()).isTrue();
    }

    @Test
    void registrationNormalizesAndStartsInTheRightStatus() {
        Tenant t = Tenant.register(
                new Tenant.Registration(
                        "  Acme ",
                        " Acme Pvt Ltd ",
                        "  ",
                        "in",
                        "ap-south-1",
                        "Admin@Acme.IN",
                        " Asha ",
                        "Acme.IN",
                        SignupSource.ADMIN),
                true);

        assertThat(t.getCode()).isEqualTo("acme");
        assertThat(t.getName()).isEqualTo("Acme Pvt Ltd");
        assertThat(t.getLegalName()).isNull();
        assertThat(t.getCountry()).isEqualTo("IN");
        assertThat(t.getPrimaryAdminEmail()).isEqualTo("admin@acme.in");
        assertThat(t.getStatus()).isEqualTo(TenantStatus.TRIAL);
    }

    @Test
    void illegalMoveIsRejectedByTheEntityToo() {
        Tenant t = Tenant.register(
                new Tenant.Registration(
                        "acme", "Acme", null, "IN", "ap-south-1", "a@acme.in", "A", null, SignupSource.ADMIN),
                false);

        assertThatThrownBy(() -> t.moveTo(TenantStatus.CLOSED)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void trialSubscriptionRunsForTrialDays() {
        Subscription s =
                Subscription.start(UUID.randomUUID(), plan(14, BillingPeriod.MONTHLY), LocalDate.of(2026, 1, 25));

        assertThat(s.getStatus()).isEqualTo(SubscriptionStatus.TRIALING);
        assertThat(s.getPeriodEnd()).isEqualTo(LocalDate.of(2026, 2, 8));
    }

    @Test
    void paidSubscriptionRunsOneBillingPeriodWithPriceSnapshot() {
        Subscription monthly =
                Subscription.start(UUID.randomUUID(), plan(null, BillingPeriod.MONTHLY), LocalDate.of(2026, 1, 31));
        Subscription annual =
                Subscription.start(UUID.randomUUID(), plan(null, BillingPeriod.ANNUAL), LocalDate.of(2026, 3, 1));

        assertThat(monthly.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(monthly.getPeriodEnd()).as("end of February").isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(annual.getPeriodEnd()).isEqualTo(LocalDate.of(2027, 3, 1));
        assertThat(monthly.getPriceAmount()).isEqualByComparingTo("99.00");
    }
}
