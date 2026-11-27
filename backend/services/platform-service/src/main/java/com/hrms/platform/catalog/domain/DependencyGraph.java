package com.hrms.platform.catalog.domain;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Module dependency rules (FRD 01, PLT-015): a plan may only contain a module if everything it
 * needs (directly or transitively) is in the plan or always included. Pure logic, no I/O.
 */
public final class DependencyGraph {

    private final Map<String, Set<String>> directDependencies;
    private final Set<String> alwaysIncluded;
    private final Set<String> notAssignable;

    public DependencyGraph(
            Map<String, Set<String>> directDependencies, Set<String> alwaysIncluded, Set<String> notAssignable) {
        Map<String, Set<String>> copy = new HashMap<>();
        directDependencies.forEach((k, v) -> copy.put(k, Set.copyOf(v)));
        this.directDependencies = Map.copyOf(copy);
        this.alwaysIncluded = Set.copyOf(alwaysIncluded);
        this.notAssignable = Set.copyOf(notAssignable);
        validate();
    }

    public static DependencyGraph of(Collection<Module> modules) {
        Map<String, Set<String>> deps = new HashMap<>();
        Set<String> always = new HashSet<>();
        Set<String> notAssignable = new HashSet<>();
        for (Module m : modules) {
            deps.put(m.getCode(), m.getDependsOn());
            if (m.isAlwaysIncluded()) {
                always.add(m.getCode());
            }
            if (!m.isAssignable()) {
                notAssignable.add(m.getCode());
            }
        }
        return new DependencyGraph(deps, always, notAssignable);
    }

    public boolean contains(String code) {
        return directDependencies.containsKey(code);
    }

    public boolean isAssignable(String code) {
        return contains(code) && !notAssignable.contains(code);
    }

    public Set<String> alwaysIncluded() {
        return alwaysIncluded;
    }

    /** All modules {@code code} needs, directly or transitively (excluding itself). */
    public Set<String> transitiveDependencies(String code) {
        requireKnown(code);
        Set<String> result = new TreeSet<>();
        Deque<String> todo = new ArrayDeque<>(directDependencies.get(code));
        while (!todo.isEmpty()) {
            String next = todo.pop();
            if (result.add(next)) {
                todo.addAll(directDependencies.get(next));
            }
        }
        return result;
    }

    /**
     * For each selected module, the dependencies that neither the selection nor the always-included
     * modules provide. Empty map = the selection is valid.
     */
    public Map<String, Set<String>> missingDependencies(Collection<String> selected) {
        Set<String> available = new HashSet<>(selected);
        available.addAll(alwaysIncluded);
        Map<String, Set<String>> missing = new LinkedHashMap<>();
        for (String code : new TreeSet<>(selected)) {
            Set<String> lacking = new TreeSet<>(transitiveDependencies(code));
            lacking.removeAll(available);
            if (!lacking.isEmpty()) {
                missing.put(code, lacking);
            }
        }
        return missing;
    }

    /** The full module set a tenant gets: selection + always-included + everything they need. */
    public Set<String> completeSet(Collection<String> selected) {
        Set<String> all = new TreeSet<>(alwaysIncluded);
        for (String code : selected) {
            all.add(code);
            all.addAll(transitiveDependencies(code));
        }
        return all;
    }

    private void requireKnown(String code) {
        if (!contains(code)) {
            throw new IllegalArgumentException("Unknown module " + code);
        }
    }

    /** Fail fast on bad catalog data: unknown references, and cycles (A needs B needs A). */
    private void validate() {
        directDependencies.forEach((module, deps) -> deps.forEach(dep -> {
            if (!directDependencies.containsKey(dep)) {
                throw new IllegalStateException(module + " depends on unknown module " + dep);
            }
        }));
        Set<String> done = new HashSet<>();
        for (String start : directDependencies.keySet()) {
            detectCycle(start, new ArrayDeque<>(), new HashSet<>(), done);
        }
    }

    private void detectCycle(String node, Deque<String> path, Set<String> onPath, Set<String> done) {
        if (done.contains(node)) {
            return;
        }
        if (!onPath.add(node)) {
            List<String> cycle = List.copyOf(path);
            throw new IllegalStateException("Module dependency cycle: " + cycle + " -> " + node);
        }
        path.addLast(node);
        for (String dep : directDependencies.get(node)) {
            detectCycle(dep, path, onPath, done);
        }
        path.removeLast();
        onPath.remove(node);
        done.add(node);
    }
}
