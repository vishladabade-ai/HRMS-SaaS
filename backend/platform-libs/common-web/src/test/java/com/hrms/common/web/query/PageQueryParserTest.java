package com.hrms.common.web.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hrms.common.web.error.Exceptions.BadRequestException;
import java.lang.annotation.Annotation;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

class PageQueryParserTest {

    private final PageQueryParser parser = new PageQueryParser(20, 200);

    private static QuerySpec spec(String[] sortable, String[] filterable, String defaultSort, boolean searchable) {
        return new QuerySpec() {
            @Override
            public Class<? extends Annotation> annotationType() {
                return QuerySpec.class;
            }

            @Override
            public String[] sortable() {
                return sortable;
            }

            @Override
            public String[] filterable() {
                return filterable;
            }

            @Override
            public String defaultSort() {
                return defaultSort;
            }

            @Override
            public boolean searchable() {
                return searchable;
            }
        };
    }

    private static final QuerySpec EMPLOYEES =
            spec(new String[] {"lastName", "joinDate"}, new String[] {"status", "joinDate"}, "lastName,asc", true);

    private static Map<String, String[]> params(String... kv) {
        Map<String, String[]> map = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.merge(kv[i], new String[] {kv[i + 1]}, (a, b) -> {
                String[] merged = new String[a.length + b.length];
                System.arraycopy(a, 0, merged, 0, a.length);
                System.arraycopy(b, 0, merged, a.length, b.length);
                return merged;
            });
        }
        return map;
    }

    @Test
    void defaultsWhenNothingGiven() {
        PageQuery q = parser.parse(params(), EMPLOYEES);

        assertThat(q.page()).isZero();
        assertThat(q.size()).isEqualTo(20);
        assertThat(q.sort()).containsExactly(Sort.Order.asc("lastName"));
        assertThat(q.filters()).isEmpty();
        assertThat(q.search()).isEmpty();
    }

    @Test
    void parsesFullQuery() {
        PageQuery q = parser.parse(
                params(
                        "page", "2",
                        "size", "50",
                        "sort", "joinDate,desc",
                        "sort", "lastName",
                        "filter", "status:in:ACTIVE,PROBATION",
                        "filter", "joinDate:between:2026-01-01,2026-03-31",
                        "q", "  priya  "),
                EMPLOYEES);

        assertThat(q.toPageable().getPageNumber()).isEqualTo(2);
        assertThat(q.toPageable().getPageSize()).isEqualTo(50);
        assertThat(q.sort()).containsExactly(Sort.Order.desc("joinDate"), Sort.Order.asc("lastName"));
        assertThat(q.filtersFor("status").getFirst().values()).containsExactly("ACTIVE", "PROBATION");
        assertThat(q.filtersFor("joinDate").getFirst().operator()).isEqualTo(FilterOperator.BETWEEN);
        assertThat(q.search()).contains("priya");
    }

    @Test
    void valueMayContainColons() {
        PageQuery q = parser.parse(params("filter", "joinDate:gte:2026-01-01T10:15:00Z"), EMPLOYEES);

        assertThat(q.filters().getFirst().value()).isEqualTo("2026-01-01T10:15:00Z");
    }

    @Test
    void rejectsNonWhitelistedFieldsAndBadValuesTogether() {
        assertThatThrownBy(() -> parser.parse(
                        params(
                                "size", "500",
                                "sort", "salary,desc",
                                "filter", "pan:eq:ABCDE1234F",
                                "filter", "status:approx:x",
                                "filter", "joinDate:between:2026-01-01"),
                        EMPLOYEES))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> {
                    BadRequestException bre = (BadRequestException) ex;
                    assertThat(bre.getCode()).isEqualTo("INVALID_QUERY");
                    assertThat(bre.getDetails())
                            .extracting(d -> d.code())
                            .containsExactlyInAnyOrder(
                                    "OUT_OF_RANGE",
                                    "NOT_SORTABLE",
                                    "NOT_FILTERABLE",
                                    "UNKNOWN_OPERATOR",
                                    "INVALID_VALUE");
                });
    }

    @Test
    void withoutSpecNothingIsSortableOrFilterable() {
        assertThatThrownBy(() -> parser.parse(params("sort", "id"), null)).isInstanceOf(BadRequestException.class);
        assertThat(parser.parse(params("page", "1"), null).page()).isEqualTo(1);
    }

    @Test
    void searchRejectedWhenNotSearchable() {
        QuerySpec notSearchable = spec(new String[0], new String[0], "", false);

        assertThatThrownBy(() -> parser.parse(params("q", "x"), notSearchable)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void nullOperatorTakesBoolean() {
        QuerySpec s = spec(new String[0], new String[] {"managerId"}, "", false);

        assertThat(parser.parse(params("filter", "managerId:null:true"), s).filters())
                .hasSize(1);
        assertThatThrownBy(() -> parser.parse(params("filter", "managerId:null:maybe"), s))
                .isInstanceOf(BadRequestException.class);
    }
}
