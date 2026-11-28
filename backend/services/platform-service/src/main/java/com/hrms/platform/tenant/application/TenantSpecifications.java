package com.hrms.platform.tenant.application;

import com.hrms.common.web.error.ApiFieldError;
import com.hrms.common.web.error.ErrorCodes;
import com.hrms.common.web.error.Exceptions.BadRequestException;
import com.hrms.common.web.query.FilterCriterion;
import com.hrms.common.web.query.PageQuery;
import com.hrms.platform.tenant.domain.SignupSource;
import com.hrms.platform.tenant.domain.Tenant;
import com.hrms.platform.tenant.domain.TenantStatus;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.springframework.data.jpa.domain.Specification;

/** Database-side filtering and search for the tenant list (never filtered in memory). */
final class TenantSpecifications {

    private TenantSpecifications() {}

    static Specification<Tenant> from(PageQuery query) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            for (FilterCriterion f : query.filters()) {
                switch (f.field()) {
                    case "status" -> predicates.add(root.get("status").in(values(f, TenantStatus::valueOf)));
                    case "signupSource" ->
                        predicates.add(root.get("signupSource").in(values(f, SignupSource::valueOf)));
                    case "country" ->
                        predicates.add(root.get("country").in(values(f, s -> s.toUpperCase(Locale.ROOT))));
                    default -> throw invalid(f.field(), "NOT_FILTERABLE", "cannot filter by '" + f.field() + "'");
                }
            }
            query.search().ifPresent(text -> {
                String pattern = "%" + escapeLike(text.toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, '\\'),
                        cb.like(cb.lower(root.get("code")), pattern, '\\')));
            });
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** Tenant filters support eq and in; values are validated, so a typo is a 400, not an empty page. */
    private static <T> List<T> values(FilterCriterion f, Function<String, T> parse) {
        switch (f.operator()) {
            case EQ, IN -> {
                List<T> parsed = new ArrayList<>();
                for (String v : f.values()) {
                    try {
                        parsed.add(parse.apply(v.trim().toUpperCase(Locale.ROOT)));
                    } catch (IllegalArgumentException e) {
                        throw invalid(f.field(), "INVALID_VALUE", "'" + v + "' is not a valid " + f.field());
                    }
                }
                return parsed;
            }
            default -> throw invalid(f.field(), "UNSUPPORTED_OPERATOR", "tenant filters support eq and in only");
        }
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static BadRequestException invalid(String field, String code, String message) {
        return new BadRequestException(
                ErrorCodes.INVALID_QUERY, "Invalid list query", List.of(new ApiFieldError("filter", code, message)));
    }
}
