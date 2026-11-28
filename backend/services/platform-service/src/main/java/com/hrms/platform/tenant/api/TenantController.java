package com.hrms.platform.tenant.api;

import com.hrms.common.security.RequiresPermission;
import com.hrms.common.web.ApiResponse;
import com.hrms.common.web.query.PageQuery;
import com.hrms.common.web.query.QuerySpec;
import com.hrms.platform.tenant.application.TenantService;
import com.hrms.platform.tenant.application.TenantService.RegisterTenantCommand;
import com.hrms.platform.tenant.application.TenantViews.EntitlementsView;
import com.hrms.platform.tenant.application.TenantViews.StatusChangeView;
import com.hrms.platform.tenant.application.TenantViews.TenantSummary;
import com.hrms.platform.tenant.application.TenantViews.TenantView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Tenant management for the Product Owner (FRD 01 §3.1, PLT-001…PLT-007, PLT-017). */
@RestController
@RequestMapping("/api/v1/platform/tenants")
@Tag(name = "Tenants", description = "Organizations using HRMS")
public class TenantController {

    private final TenantService tenants;

    public TenantController(TenantService tenants) {
        this.tenants = tenants;
    }

    @GetMapping
    @RequiresPermission("platform.tenant.view")
    @Operation(summary = "List tenants. Filters: status, signupSource, country (eq/in); q searches name and code")
    public ApiResponse<List<TenantSummary>> list(
            @QuerySpec(
                            sortable = {"name", "code", "createdAt", "status"},
                            filterable = {"status", "signupSource", "country"},
                            defaultSort = "createdAt,desc",
                            searchable = true)
                    PageQuery query) {
        return ApiResponse.page(tenants.list(query));
    }

    public record PrimaryAdminRequest(
            @NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 200) String name) {}

    public record RegisterTenantRequest(
            @NotBlank
                    @Pattern(
                            regexp = "^[a-z][a-z0-9-]{2,29}$",
                            message = "use 3-30 lower-case letters, digits or '-', starting with a letter")
                    String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 200) String legalName,
            @Pattern(regexp = "^[A-Z]{2}$", message = "ISO 3166 two-letter country code") String country,
            @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,39}$") String planCode,
            @NotNull @Valid PrimaryAdminRequest primaryAdmin,
            @Size(max = 253) @Pattern(regexp = "^[a-z0-9.-]+\\.[a-z]{2,}$", message = "a domain such as acme.in")
                    String companyDomain) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission("platform.tenant.create")
    @Operation(summary = "Register a tenant with its plan and primary admin (PLT-001)")
    public ApiResponse<TenantView> register(@Valid @RequestBody RegisterTenantRequest r) {
        return ApiResponse.of(tenants.register(new RegisterTenantCommand(
                r.code(),
                r.name(),
                r.legalName(),
                r.country() == null ? "IN" : r.country(),
                "ap-south-1",
                r.planCode(),
                r.primaryAdmin().email(),
                r.primaryAdmin().name(),
                r.companyDomain())));
    }

    @GetMapping("/{id}")
    @RequiresPermission("platform.tenant.view")
    @Operation(summary = "Tenant details with its current subscription (PLT-006)")
    public ApiResponse<TenantView> get(@PathVariable UUID id) {
        return ApiResponse.of(tenants.get(id));
    }

    /** @param version the version from the last GET; a stale one is rejected with 409 */
    public record UpdateTenantRequest(
            @NotNull @PositiveOrZero Long version,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 200) String legalName) {}

    @PatchMapping("/{id}")
    @RequiresPermission("platform.tenant.update")
    @Operation(summary = "Change the display and legal name (code and id never change, PLT-007)")
    public ApiResponse<TenantView> update(@PathVariable UUID id, @Valid @RequestBody UpdateTenantRequest r) {
        return ApiResponse.of(tenants.update(id, r.version(), r.name(), r.legalName()));
    }

    public record StatusChangeRequest(@NotBlank @Size(min = 5, max = 500) String reason) {}

    @PostMapping("/{id}/actions/suspend")
    @RequiresPermission("platform.tenant.suspend")
    @Operation(summary = "Suspend a tenant: its users can no longer log in (PLT-004/005)")
    public ApiResponse<TenantView> suspend(@PathVariable UUID id, @Valid @RequestBody StatusChangeRequest r) {
        return ApiResponse.of(tenants.suspend(id, r.reason()));
    }

    @PostMapping("/{id}/actions/reactivate")
    @RequiresPermission("platform.tenant.suspend")
    @Operation(summary = "Reactivate a suspended tenant")
    public ApiResponse<TenantView> reactivate(@PathVariable UUID id, @Valid @RequestBody StatusChangeRequest r) {
        return ApiResponse.of(tenants.reactivate(id, r.reason()));
    }

    @GetMapping("/{id}/status-history")
    @RequiresPermission("platform.tenant.view")
    public ApiResponse<List<StatusChangeView>> statusHistory(@PathVariable UUID id) {
        return ApiResponse.of(tenants.statusHistory(id));
    }

    @GetMapping("/{id}/entitlements")
    @RequiresPermission("platform.tenant.view")
    @Operation(summary = "Modules, limits and access flags the tenant has right now (PLT-017)")
    public ApiResponse<EntitlementsView> entitlements(@PathVariable UUID id) {
        return ApiResponse.of(tenants.entitlements(id));
    }
}
