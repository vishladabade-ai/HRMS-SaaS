package com.hrms.platform.catalog.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;
import org.hibernate.annotations.Immutable;

/**
 * One of the 40 product modules. Reference data maintained by Flyway migrations, so read-only in
 * the application (and therefore not an audited entity).
 */
@Entity
@Immutable
@Table(name = "module")
public class Module {

    @Id
    @Column(name = "code", length = 40)
    private String code;

    @Column(name = "number", nullable = false)
    private int number;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ModuleCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ModuleStatus status;

    @Column(name = "planned_release", nullable = false, length = 5)
    private String plannedRelease;

    @Column(name = "always_included", nullable = false)
    private boolean alwaysIncluded;

    @Column(nullable = false)
    private boolean assignable;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** Direct dependencies only; see {@link DependencyGraph} for the transitive view. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "module_dependency", joinColumns = @JoinColumn(name = "module_code"))
    @Column(name = "depends_on_code", length = 40)
    private Set<String> dependsOn = new HashSet<>();

    protected Module() {}

    public String getCode() {
        return code;
    }

    public int getNumber() {
        return number;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public ModuleCategory getCategory() {
        return category;
    }

    public ModuleStatus getStatus() {
        return status;
    }

    public String getPlannedRelease() {
        return plannedRelease;
    }

    public boolean isAlwaysIncluded() {
        return alwaysIncluded;
    }

    public boolean isAssignable() {
        return assignable;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public Set<String> getDependsOn() {
        return Set.copyOf(dependsOn);
    }
}
