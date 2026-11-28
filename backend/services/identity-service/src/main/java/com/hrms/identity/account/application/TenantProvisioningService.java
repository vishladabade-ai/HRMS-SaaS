package com.hrms.identity.account.application;

import com.hrms.identity.account.domain.RoleRepository;
import com.hrms.identity.account.domain.RoleTemplates;
import com.hrms.identity.account.domain.TenantState;
import com.hrms.identity.account.domain.TenantStateRepository;
import com.hrms.identity.account.domain.UserAccount;
import com.hrms.identity.account.domain.UserAccountRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reacts to platform-service tenant events. Every operation is idempotent ("ensure"), so a
 * re-delivered or replayed event changes nothing the second time.
 */
@Service
public class TenantProvisioningService {

    private static final Logger log = LoggerFactory.getLogger(TenantProvisioningService.class);

    private final TenantStateRepository tenants;
    private final UserAccountRepository users;
    private final RoleRepository roles;
    private final BootstrapService bootstrap;
    private final InvitationService invitations;
    private final Clock clock;

    public TenantProvisioningService(
            TenantStateRepository tenants,
            UserAccountRepository users,
            RoleRepository roles,
            BootstrapService bootstrap,
            InvitationService invitations,
            Clock clock) {
        this.tenants = tenants;
        this.users = users;
        this.roles = roles;
        this.bootstrap = bootstrap;
        this.invitations = invitations;
        this.clock = clock;
    }

    /** New tenant: record its status, create its default roles, invite its primary admin. */
    @Transactional
    public void tenantCreated(UUID tenantId, String code, String status, String adminEmail, String adminName) {
        recordStatus(tenantId, code, status);
        bootstrap.ensureTenantRoles(tenantId);

        String email = UserAccount.normalizeEmail(adminEmail);
        var existing = users.findByEmail(email);
        if (existing.isPresent()) {
            if (!tenantId.equals(existing.get().getTenantId())) {
                // One login per person (FRD 03): the address already belongs to another tenant or a
                // platform user. Platform support must resolve it; never attach it to this tenant.
                log.warn(
                        "Primary admin of tenant {} not invited: the email is already used by another account",
                        tenantId);
            }
            return;
        }
        UserAccount admin = UserAccount.tenantUser(tenantId, email, adminName);
        admin.assign(roles.findByTenantIdAndCode(tenantId, RoleTemplates.ORG_ADMIN.code())
                .orElseThrow());
        admin.assign(roles.findByTenantIdAndCode(tenantId, RoleTemplates.SUPER_HR_ADMIN.code())
                .orElseThrow());
        users.save(admin);
        invitations.issue(admin, true); // sent after commit; a redelivered event never reaches here
        log.info("Invited primary admin {} for tenant {} ({})", admin.getId(), tenantId, code);
    }

    @Transactional
    public void tenantStatusChanged(UUID tenantId, String code, String status) {
        recordStatus(tenantId, code, status);
        log.info("Tenant {} ({}) is now {}", tenantId, code, status);
    }

    private void recordStatus(UUID tenantId, String code, String status) {
        Instant now = Instant.now(clock);
        tenants.findById(tenantId)
                .ifPresentOrElse(
                        t -> t.update(status, now), () -> tenants.save(new TenantState(tenantId, code, status, now)));
    }
}
