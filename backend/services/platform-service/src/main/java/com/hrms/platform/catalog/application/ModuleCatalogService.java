package com.hrms.platform.catalog.application;

import com.hrms.common.web.error.ApiFieldError;
import com.hrms.common.web.error.ErrorCodes;
import com.hrms.common.web.error.Exceptions.BadRequestException;
import com.hrms.common.web.error.Exceptions.BusinessRuleException;
import com.hrms.common.web.error.Exceptions.NotFoundException;
import com.hrms.common.web.query.FilterCriterion;
import com.hrms.common.web.query.PageQuery;
import com.hrms.platform.catalog.domain.DependencyGraph;
import com.hrms.platform.catalog.domain.Module;
import com.hrms.platform.catalog.domain.ModuleRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Product module catalog. The catalog is ~40 rows of reference data, so it is loaded whole and
 * filtered/sorted in memory; no database query per filter.
 */
@Service
@Transactional(readOnly = true)
public class ModuleCatalogService {

    public static final String MODULE_NOT_ASSIGNABLE = "MODULE_NOT_ASSIGNABLE";
    public static final String UNKNOWN_MODULE = "UNKNOWN_MODULE";

    private static final Map<String, Function<ModuleView, Object>> FIELDS = Map.of(
            "category", ModuleView::category,
            "status", ModuleView::status,
            "plannedRelease", ModuleView::plannedRelease,
            "alwaysIncluded", ModuleView::alwaysIncluded,
            "number", ModuleView::number,
            "name", ModuleView::name,
            "sortOrder", ModuleView::sortOrder);

    private final ModuleRepository modules;

    public ModuleCatalogService(ModuleRepository modules) {
        this.modules = modules;
    }

    public Page<ModuleView> list(PageQuery query) {
        List<ModuleView> all = views();
        List<ModuleView> matching = all.stream()
                .filter(v -> query.filters().stream().allMatch(f -> matches(v, f)))
                .sorted(comparator(query.sort()))
                .toList();
        int from = Math.min(query.page() * query.size(), matching.size());
        int to = Math.min(from + query.size(), matching.size());
        return new PageImpl<>(matching.subList(from, to), query.toPageable(), matching.size());
    }

    public ModuleView get(String code) {
        List<Module> catalog = modules.findAll();
        DependencyGraph graph = DependencyGraph.of(catalog);
        return catalog.stream()
                .filter(m -> m.getCode().equals(code))
                .findFirst()
                .map(m -> ModuleView.of(m, graph.transitiveDependencies(m.getCode())))
                .orElseThrow(() -> NotFoundException.of("Module"));
    }

    /** PLT-015: can these modules form a plan? */
    public DependencyCheck check(Collection<String> selectedCodes) {
        DependencyGraph graph = DependencyGraph.of(modules.findAll());
        Set<String> selected = Set.copyOf(selectedCodes);

        List<ApiFieldError> unknown = selected.stream()
                .filter(c -> !graph.contains(c))
                .sorted()
                .map(c -> new ApiFieldError("modules", UNKNOWN_MODULE, "unknown module '" + c + "'"))
                .toList();
        if (!unknown.isEmpty()) {
            throw new BadRequestException(ErrorCodes.VALIDATION_FAILED, "Unknown modules", unknown);
        }
        List<String> notAssignable =
                selected.stream().filter(c -> !graph.isAssignable(c)).sorted().toList();
        if (!notAssignable.isEmpty()) {
            throw new BusinessRuleException(
                    MODULE_NOT_ASSIGNABLE, "These modules cannot be part of a plan: " + notAssignable);
        }

        Map<String, Set<String>> missing = graph.missingDependencies(selected);
        Set<String> complete = graph.completeSet(selected);
        return new DependencyCheck(missing.isEmpty(), missing, complete);
    }

    private List<ModuleView> views() {
        List<Module> catalog = modules.findAll();
        DependencyGraph graph = DependencyGraph.of(catalog);
        return catalog.stream()
                .map(m -> ModuleView.of(m, graph.transitiveDependencies(m.getCode())))
                .toList();
    }

    private static boolean matches(ModuleView view, FilterCriterion f) {
        String actual = String.valueOf(FIELDS.get(f.field()).apply(view)).toUpperCase(Locale.ROOT);
        return switch (f.operator()) {
            case EQ -> actual.equals(f.value().toUpperCase(Locale.ROOT));
            case IN -> f.values().stream().anyMatch(v -> actual.equals(v.toUpperCase(Locale.ROOT)));
            default ->
                throw new BadRequestException(
                        ErrorCodes.INVALID_QUERY,
                        "Invalid list query",
                        List.of(new ApiFieldError(
                                "filter", "UNSUPPORTED_OPERATOR", "module filters support eq and in only")));
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Comparator<ModuleView> comparator(List<Sort.Order> orders) {
        Comparator<ModuleView> result = Comparator.comparingInt(ModuleView::sortOrder);
        if (orders.isEmpty()) {
            return result;
        }
        Comparator<ModuleView> chain = null;
        for (Sort.Order order : orders) {
            Function<ModuleView, Object> getter = FIELDS.get(order.getProperty());
            Comparator<ModuleView> c = Comparator.comparing(v -> (Comparable) getter.apply(v));
            if (order.isDescending()) {
                c = c.reversed();
            }
            chain = chain == null ? c : chain.thenComparing(c);
        }
        return chain.thenComparing(result);
    }
}
