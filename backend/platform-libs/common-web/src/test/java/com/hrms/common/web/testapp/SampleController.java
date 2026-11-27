package com.hrms.common.web.testapp;

import com.hrms.common.web.ApiResponse;
import com.hrms.common.web.PageMeta;
import com.hrms.common.web.error.Exceptions.BusinessRuleException;
import com.hrms.common.web.error.Exceptions.NotFoundException;
import com.hrms.common.web.money.Money;
import com.hrms.common.web.query.PageQuery;
import com.hrms.common.web.query.QuerySpec;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/samples")
class SampleController {

    record CreateSample(@NotBlank String name, @Email String email) {}

    record SampleDto(String name, Money salary) {}

    @GetMapping("/{id}")
    ApiResponse<SampleDto> get(@PathVariable String id) {
        if (id.equals("missing")) {
            throw NotFoundException.of("Employee");
        }
        return ApiResponse.of(new SampleDto("Priya", Money.inr("125000.5")));
    }

    @GetMapping
    ApiResponse<List<String>> list(
            @QuerySpec(sortable = "name", filterable = "status", defaultSort = "name,asc") PageQuery query) {
        String echo =
                query.sort().getFirst().getProperty() + "|" + query.filters().size();
        return ApiResponse.list(List.of(echo), new PageMeta(query.page(), query.size(), 1, 1));
    }

    @PostMapping
    ApiResponse<String> create(@Valid @RequestBody CreateSample body) {
        return ApiResponse.of(body.name());
    }

    @GetMapping("/limited")
    ApiResponse<Integer> limited(@RequestParam @Max(10) int count) {
        return ApiResponse.of(count);
    }

    @GetMapping("/rule")
    ApiResponse<Void> rule() {
        throw new BusinessRuleException("LEAVE_BALANCE_INSUFFICIENT", "Not enough leave balance");
    }

    @GetMapping("/stale")
    ApiResponse<Void> stale() {
        throw new OptimisticLockingFailureException("row version 3 != 4");
    }

    @GetMapping("/duplicate")
    ApiResponse<Void> duplicate() {
        throw new DataIntegrityViolationException("Duplicate entry 'x' for key 'ux_employee_email'");
    }

    @GetMapping("/boom")
    ApiResponse<Void> boom() {
        throw new IllegalStateException("secret internal detail");
    }
}
