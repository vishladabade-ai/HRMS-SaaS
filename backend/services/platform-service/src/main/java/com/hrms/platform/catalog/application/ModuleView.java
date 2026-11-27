package com.hrms.platform.catalog.application;

import com.hrms.platform.catalog.domain.Module;
import com.hrms.platform.catalog.domain.ModuleCategory;
import com.hrms.platform.catalog.domain.ModuleStatus;
import java.util.Set;
import java.util.TreeSet;

/** Read model of a module, with its direct and transitive dependencies. */
public record ModuleView(
        String code,
        int number,
        String name,
        String description,
        ModuleCategory category,
        ModuleStatus status,
        String plannedRelease,
        boolean alwaysIncluded,
        boolean assignable,
        int sortOrder,
        Set<String> dependsOn,
        Set<String> requiresAll) {

    static ModuleView of(Module m, Set<String> transitive) {
        return new ModuleView(
                m.getCode(),
                m.getNumber(),
                m.getName(),
                m.getDescription(),
                m.getCategory(),
                m.getStatus(),
                m.getPlannedRelease(),
                m.isAlwaysIncluded(),
                m.isAssignable(),
                m.getSortOrder(),
                new TreeSet<>(m.getDependsOn()),
                transitive);
    }
}
