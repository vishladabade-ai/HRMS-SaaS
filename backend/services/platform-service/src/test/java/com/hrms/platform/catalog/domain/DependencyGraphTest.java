package com.hrms.platform.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DependencyGraphTest {

    private static final Map<String, Set<String>> DEPS = Map.of(
            "ORGANIZATION", Set.of(),
            "CORE_HR", Set.of("ORGANIZATION"),
            "PAYROLL", Set.of("CORE_HR"),
            "COMPLIANCE", Set.of("PAYROLL"),
            "LEAVE", Set.of("CORE_HR"),
            "PLATFORM", Set.of());

    private final DependencyGraph graph = new DependencyGraph(DEPS, Set.of("ORGANIZATION"), Set.of("PLATFORM"));

    @Test
    void transitiveDependencies() {
        assertThat(graph.transitiveDependencies("COMPLIANCE")).containsExactly("CORE_HR", "ORGANIZATION", "PAYROLL");
        assertThat(graph.transitiveDependencies("ORGANIZATION")).isEmpty();
    }

    @Test
    void reportsMissingDependenciesPerModuleIgnoringAlwaysIncluded() {
        Map<String, Set<String>> missing = graph.missingDependencies(List.of("COMPLIANCE", "LEAVE"));

        assertThat(missing).containsOnlyKeys("COMPLIANCE", "LEAVE");
        assertThat(missing.get("COMPLIANCE")).containsExactly("CORE_HR", "PAYROLL");
        assertThat(missing.get("LEAVE")).containsExactly("CORE_HR");
    }

    @Test
    void validSelectionHasNothingMissing() {
        assertThat(graph.missingDependencies(List.of("CORE_HR", "PAYROLL", "LEAVE")))
                .isEmpty();
    }

    @Test
    void completeSetAddsDependenciesAndAlwaysIncluded() {
        assertThat(graph.completeSet(List.of("PAYROLL"))).containsExactly("CORE_HR", "ORGANIZATION", "PAYROLL");
    }

    @Test
    void assignability() {
        assertThat(graph.isAssignable("PAYROLL")).isTrue();
        assertThat(graph.isAssignable("PLATFORM")).isFalse();
        assertThat(graph.isAssignable("NOPE")).isFalse();
    }

    @Test
    void rejectsCycles() {
        Map<String, Set<String>> cyclic = Map.of("A", Set.of("B"), "B", Set.of("C"), "C", Set.of("A"));

        assertThatThrownBy(() -> new DependencyGraph(cyclic, Set.of(), Set.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("cycle");
    }

    @Test
    void rejectsUnknownReferences() {
        assertThatThrownBy(() -> new DependencyGraph(Map.of("A", Set.of("GHOST")), Set.of(), Set.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GHOST");
    }
}
