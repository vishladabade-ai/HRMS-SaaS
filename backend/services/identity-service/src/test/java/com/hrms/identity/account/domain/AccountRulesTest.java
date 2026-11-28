package com.hrms.identity.account.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountRulesTest {

    private final UUID tenant = UUID.randomUUID();

    @Test
    void tenantRolesCannotHoldPlatformPermissions() {
        assertThatThrownBy(() -> Role.forTenant(tenant, "X", "X", null, false, List.of("platform.tenant.view")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void usersOnlyGetRolesOfTheirOwnTenant() {
        UserAccount user = UserAccount.tenantUser(tenant, "A@Example.com", "A");
        Role otherTenantRole =
                Role.forTenant(UUID.randomUUID(), "HR", "HR", null, false, List.of("corehr.employee.view"));
        Role platformRole = Role.platform("PRODUCT_OWNER", "PO", null, List.of("platform.tenant.view"));

        assertThatThrownBy(() -> user.assign(otherTenantRole)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> user.assign(platformRole)).isInstanceOf(IllegalArgumentException.class);
        assertThat(user.getEmail()).as("normalized").isEqualTo("a@example.com");
    }

    @Test
    void locksAfterMaxFailuresAndUnlocksAfterTheLockPeriod() {
        UserAccount user = UserAccount.tenantUser(tenant, "a@example.com", "A");
        user.activateWithPassword("{bcrypt}x");
        Instant now = Instant.parse("2026-11-28T10:00:00Z");

        for (int i = 0; i < 4; i++) {
            user.recordFailedLogin(5, Duration.ofMinutes(15), now);
        }
        assertThat(user.isLocked(now)).isFalse();
        user.recordFailedLogin(5, Duration.ofMinutes(15), now);
        assertThat(user.isLocked(now)).isTrue();
        assertThat(user.isLocked(now.plus(Duration.ofMinutes(16)))).isFalse();
    }

    @Test
    void invitedUsersCannotLogIn() {
        UserAccount user = UserAccount.tenantUser(tenant, "a@example.com", "A");

        assertThat(user.canLogIn()).isFalse();
        user.activateWithPassword("{bcrypt}x");
        assertThat(user.canLogIn()).isTrue();
    }
}
