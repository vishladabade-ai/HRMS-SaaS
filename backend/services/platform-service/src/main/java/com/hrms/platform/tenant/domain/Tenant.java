package com.hrms.platform.tenant.domain;

import com.hrms.common.audit.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.Locale;

/**
 * An organization using HRMS (FRD 01 §3.1). Platform data: the tenant's own id is the tenant_id
 * every other service uses. Code and id never change after creation (PLT-007).
 */
@Entity
@Table(name = "tenant")
public class Tenant extends AuditedEntity {

    @Column(nullable = false, length = 30, updatable = false)
    private String code;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "legal_name", length = 200)
    private String legalName;

    @Column(nullable = false, length = 2, updatable = false, columnDefinition = "CHAR(2)")
    private String country;

    @Column(nullable = false, length = 20, updatable = false)
    private String region;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private TenantStatus status;

    @Column(name = "primary_admin_email", nullable = false, length = 254)
    private String primaryAdminEmail;

    @Column(name = "primary_admin_name", nullable = false, length = 200)
    private String primaryAdminName;

    @Column(name = "company_domain", length = 253)
    private String companyDomain;

    @Enumerated(EnumType.STRING)
    @Column(name = "signup_source", nullable = false, length = 20, updatable = false)
    private SignupSource signupSource;

    protected Tenant() {}

    /** Details captured at registration. */
    public record Registration(
            String code,
            String name,
            String legalName,
            String country,
            String region,
            String adminEmail,
            String adminName,
            String companyDomain,
            SignupSource source) {}

    /** A new tenant starts in TRIAL on a trial plan, otherwise ACTIVE. */
    public static Tenant register(Registration r, boolean onTrial) {
        Tenant t = new Tenant();
        t.code = normalizeCode(r.code());
        t.name = r.name().trim();
        t.legalName = blankToNull(r.legalName());
        t.country = r.country().toUpperCase(Locale.ROOT);
        t.region = r.region();
        t.primaryAdminEmail = r.adminEmail().trim().toLowerCase(Locale.ROOT);
        t.primaryAdminName = r.adminName().trim();
        t.companyDomain =
                r.companyDomain() == null ? null : r.companyDomain().trim().toLowerCase(Locale.ROOT);
        t.signupSource = r.source();
        t.status = onTrial ? TenantStatus.TRIAL : TenantStatus.ACTIVE;
        return t;
    }

    public static String normalizeCode(String code) {
        return code == null ? null : code.trim().toLowerCase(Locale.ROOT);
    }

    /** Applies a status change the caller has already validated with {@link TenantStatus#canMoveTo}. */
    public TenantStatus moveTo(TenantStatus target) {
        if (!status.canMoveTo(target)) {
            throw new IllegalStateException("Tenant cannot move from " + status + " to " + target);
        }
        TenantStatus previous = status;
        status = target;
        return previous;
    }

    public void rename(String newName, String newLegalName) {
        this.name = newName.trim();
        this.legalName = blankToNull(newLegalName);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getLegalName() {
        return legalName;
    }

    public String getCountry() {
        return country;
    }

    public String getRegion() {
        return region;
    }

    public TenantStatus getStatus() {
        return status;
    }

    public String getPrimaryAdminEmail() {
        return primaryAdminEmail;
    }

    public String getPrimaryAdminName() {
        return primaryAdminName;
    }

    public String getCompanyDomain() {
        return companyDomain;
    }

    public SignupSource getSignupSource() {
        return signupSource;
    }
}
