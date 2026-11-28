package com.hrms.platform.plan.api;

import com.hrms.common.security.RequiresPermission;
import com.hrms.common.web.ApiResponse;
import com.hrms.common.web.money.Money;
import com.hrms.platform.plan.application.LimitsView;
import com.hrms.platform.plan.application.PlanService;
import com.hrms.platform.plan.application.PlanService.CreatePlanCommand;
import com.hrms.platform.plan.application.PlanService.PlanView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Plan catalogue (FRD 01 §3.2). Plans are few (tens), so the list is not paginated. */
@RestController
@RequestMapping("/api/v1/platform/plans")
@Tag(name = "Plans", description = "Sellable plans: modules, limits, price")
public class PlanController {

    private final PlanService plans;

    public PlanController(PlanService plans) {
        this.plans = plans;
    }

    @GetMapping
    @RequiresPermission({"platform.plan.configure", "platform.tenant.create", "platform.tenant.view"})
    @Operation(summary = "All plans and versions, newest version first per code")
    public ApiResponse<List<PlanView>> list() {
        return ApiResponse.of(plans.list());
    }

    @GetMapping("/{id}")
    @RequiresPermission({"platform.plan.configure", "platform.tenant.create", "platform.tenant.view"})
    public ApiResponse<PlanView> get(@PathVariable UUID id) {
        return ApiResponse.of(plans.get(id));
    }

    public record LimitsRequest(
            @Positive Integer maxEmployees, @Positive Integer maxUsers, @Positive Integer maxStorageGb) {}

    public record CreatePlanRequest(
            @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,39}$", message = "use 2-40 upper-case letters, digits or _")
                    String code,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) String description,
            @NotNull @Pattern(regexp = "PER_EMPLOYEE|FLAT") String pricingModel,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal priceAmount,
            @NotNull @Pattern(regexp = "^[A-Z]{3}$") String currency,
            @NotNull @Pattern(regexp = "MONTHLY|ANNUAL") String billingPeriod,
            @Min(1) @Max(90) Integer trialDays,
            @NotNull @Valid LimitsRequest limits,
            @NotEmpty @Size(max = 40) Set<@NotBlank String> modules) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission("platform.plan.configure")
    @Operation(summary = "Create a plan (or the next version of an existing code) as DRAFT; modules must be complete")
    public ApiResponse<PlanView> create(@Valid @RequestBody CreatePlanRequest r) {
        return ApiResponse.of(plans.create(new CreatePlanCommand(
                r.code(),
                r.name(),
                r.description(),
                r.pricingModel(),
                new Money(r.priceAmount(), r.currency()),
                r.billingPeriod(),
                r.trialDays(),
                new LimitsView(
                        r.limits().maxEmployees(),
                        r.limits().maxUsers(),
                        r.limits().maxStorageGb()),
                r.modules())));
    }

    @PostMapping("/{id}/actions/publish")
    @RequiresPermission("platform.plan.configure")
    @Operation(summary = "Make a DRAFT plan sellable; the previous published version of the code is retired")
    public ApiResponse<PlanView> publish(@PathVariable UUID id) {
        return ApiResponse.of(plans.publish(id));
    }
}
