package com.hrms.identity.account.application;

import com.hrms.identity.account.domain.Role;
import com.hrms.identity.account.domain.RoleRepository;
import com.hrms.identity.account.domain.RoleTemplates;
import com.hrms.identity.account.domain.UserAccount;
import com.hrms.identity.account.domain.UserAccountRepository;
import com.hrms.identity.account.domain.UserType;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * First-start data: platform roles + the first Product Owner, and (local development) a demo tenant
 * with its default roles and an admin. Idempotent: existing data is never changed.
 */
@Service
public class BootstrapService {

    private static final Logger log = LoggerFactory.getLogger(BootstrapService.class);

    private final UserAccountRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder passwords;

    public BootstrapService(UserAccountRepository users, RoleRepository roles, PasswordEncoder passwords) {
        this.users = users;
        this.roles = roles;
        this.passwords = passwords;
    }

    @Transactional
    public void ensurePlatform(String adminEmail, String adminName, String adminPassword) {
        for (RoleTemplates.Template t : RoleTemplates.PLATFORM) {
            roles.findByTenantIdIsNullAndCode(t.code())
                    .orElseGet(() -> roles.save(Role.platform(t.code(), t.name(), t.description(), t.permissions())));
        }
        if (users.existsByUserType(UserType.PLATFORM)) {
            return;
        }
        requirePassword(adminPassword, "platform admin");
        UserAccount admin = UserAccount.platformUser(adminEmail, adminName);
        admin.activateWithPassword(passwords.encode(adminPassword));
        admin.assign(roles.findByTenantIdIsNullAndCode(RoleTemplates.PRODUCT_OWNER.code())
                .orElseThrow());
        users.save(admin);
        log.warn("Created first Product Owner account {} — change its password", admin.getEmail());
    }

    /** Tenant default roles; called for every new tenant (and for the local demo tenant). */
    @Transactional
    public void ensureTenantRoles(UUID tenantId) {
        for (RoleTemplates.Template t : RoleTemplates.TENANT) {
            roles.findByTenantIdAndCode(tenantId, t.code())
                    .orElseGet(() -> roles.save(
                            Role.forTenant(tenantId, t.code(), t.name(), t.description(), true, t.permissions())));
        }
    }

    @Transactional
    public void ensureTenantAdmin(UUID tenantId, String email, String name, String password) {
        ensureTenantRoles(tenantId);
        if (users.findByEmail(UserAccount.normalizeEmail(email)).isPresent()) {
            return;
        }
        requirePassword(password, "tenant admin");
        UserAccount admin = UserAccount.tenantUser(tenantId, email, name);
        admin.activateWithPassword(passwords.encode(password));
        admin.assign(roles.findByTenantIdAndCode(tenantId, RoleTemplates.ORG_ADMIN.code())
                .orElseThrow());
        admin.assign(roles.findByTenantIdAndCode(tenantId, RoleTemplates.SUPER_HR_ADMIN.code())
                .orElseThrow());
        users.save(admin);
        log.warn("Created tenant admin {} for tenant {}", admin.getEmail(), tenantId);
    }

    private static void requirePassword(String password, String who) {
        if (password == null || password.length() < 10) {
            throw new IllegalStateException(
                    "Bootstrap " + who + " password must be set and at least 10 characters (ACC-004)");
        }
    }
}
