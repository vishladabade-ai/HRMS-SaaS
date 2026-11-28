package com.hrms.identity.account.domain;

import com.hrms.common.audit.AuditedEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** A named set of permissions. Tenant roles have a tenant; platform roles do not. */
@Entity
@Table(name = "role")
public class Role extends AuditedEntity {

    @Column(name = "tenant_id", columnDefinition = "BINARY(16)", updatable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 60, updatable = false)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(name = "system_role", nullable = false)
    private boolean systemRole;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "role_permission", joinColumns = @JoinColumn(name = "role_id"))
    @Column(name = "permission", length = 100)
    private Set<String> permissions = new HashSet<>();

    protected Role() {}

    private Role(UUID tenantId, String code, String name, String description, boolean systemRole) {
        this.tenantId = tenantId;
        this.code = code;
        this.name = name;
        this.description = description;
        this.systemRole = systemRole;
    }

    public static Role platform(String code, String name, String description, Collection<String> permissions) {
        Role role = new Role(null, code, name, description, true);
        role.grant(permissions);
        return role;
    }

    public static Role forTenant(
            UUID tenantId,
            String code,
            String name,
            String description,
            boolean system,
            Collection<String> permissions) {
        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant roles need a tenant");
        }
        Role role = new Role(tenantId, code, name, description, system);
        role.grant(permissions);
        return role;
    }

    /** platform.* permissions can never be given to a tenant role (permission catalog). */
    public void grant(Collection<String> granted) {
        for (String p : granted) {
            if (tenantId != null && p.startsWith("platform.")) {
                throw new IllegalArgumentException("Tenant roles cannot hold platform permissions: " + p);
            }
            permissions.add(p);
        }
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public boolean isSystemRole() {
        return systemRole;
    }

    public Set<String> getPermissions() {
        return Set.copyOf(permissions);
    }
}
