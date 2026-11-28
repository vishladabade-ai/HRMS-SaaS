package com.hrms.identity.account.domain;

import com.hrms.common.audit.AuditedEntity;
import com.hrms.common.audit.Sensitive;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Someone who can log in. Email is the login name and unique across the platform (one login per
 * person, no tenant picker). Not tenant-scoped: login must find it before any tenant is known.
 */
@Entity
@Table(name = "user_account")
public class UserAccount extends AuditedEntity {

    @Column(name = "tenant_id", columnDefinition = "BINARY(16)", updatable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "user_type", nullable = false, length = 10, updatable = false)
    private UserType userType;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(nullable = false, length = 200)
    private String name;

    @Sensitive
    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private UserStatus status;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "employee_id", columnDefinition = "BINARY(16)")
    private UUID employeeId;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "user_account_role",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    protected UserAccount() {}

    private UserAccount(UserType type, UUID tenantId, String email, String name) {
        this.userType = type;
        this.tenantId = tenantId;
        this.email = normalizeEmail(email);
        this.name = name;
        this.status = UserStatus.INVITED;
    }

    public static UserAccount platformUser(String email, String name) {
        return new UserAccount(UserType.PLATFORM, null, email, name);
    }

    public static UserAccount tenantUser(UUID tenantId, String email, String name) {
        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant users need a tenant");
        }
        return new UserAccount(UserType.TENANT, tenantId, email, name);
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /** Sets the (already hashed) password and makes the account usable. */
    public void activateWithPassword(String encodedPassword) {
        this.passwordHash = encodedPassword;
        this.status = UserStatus.ACTIVE;
        this.failedAttempts = 0;
        this.lockedUntil = null;
    }

    public void assign(Role role) {
        if (userType == UserType.PLATFORM ? role.getTenantId() != null : !tenantId.equals(role.getTenantId())) {
            throw new IllegalArgumentException("Role " + role.getCode() + " belongs to a different tenant");
        }
        roles.add(role);
    }

    /** ACC-005: after {@code maxAttempts} wrong passwords the account is locked for {@code lockFor}. */
    public void recordFailedLogin(int maxAttempts, Duration lockFor, Instant now) {
        failedAttempts++;
        if (failedAttempts >= maxAttempts) {
            lockedUntil = now.plus(lockFor);
            failedAttempts = 0;
        }
    }

    public void recordSuccessfulLogin(Instant now) {
        failedAttempts = 0;
        lockedUntil = null;
        lastLoginAt = now;
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public boolean canLogIn() {
        return status == UserStatus.ACTIVE && passwordHash != null;
    }

    public Set<String> roleCodes() {
        Set<String> codes = new TreeSet<>();
        roles.forEach(r -> codes.add(r.getCode()));
        return codes;
    }

    /** Union of all role permissions: what goes into the token's perms claim. */
    public Set<String> permissions() {
        Set<String> perms = new TreeSet<>();
        roles.forEach(r -> perms.addAll(r.getPermissions()));
        return perms;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UserType getUserType() {
        return userType;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserStatus getStatus() {
        return status;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public UUID getEmployeeId() {
        return employeeId;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }
}
