package com.hrms.platform.catalog.api;

import com.hrms.common.security.RequiresPermission;
import com.hrms.common.web.ApiResponse;
import com.hrms.common.web.query.PageQuery;
import com.hrms.common.web.query.QuerySpec;
import com.hrms.platform.catalog.application.DependencyCheck;
import com.hrms.platform.catalog.application.ModuleCatalogService;
import com.hrms.platform.catalog.application.ModuleView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Product module catalog (FRD 01 §3.2). Platform users with platform.plan.configure only. */
@RestController
@RequiresPermission("platform.plan.configure")
@RequestMapping("/api/v1/platform/modules")
@Tag(name = "Module catalog", description = "The 40 product modules and their dependencies")
public class ModuleController {

    private final ModuleCatalogService catalog;

    public ModuleController(ModuleCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    @Operation(summary = "List modules. Filters: category, status, plannedRelease, alwaysIncluded (eq/in)")
    public ApiResponse<List<ModuleView>> list(
            @QuerySpec(
                            sortable = {"number", "name", "sortOrder", "category", "plannedRelease"},
                            filterable = {"category", "status", "plannedRelease", "alwaysIncluded"},
                            defaultSort = "sortOrder,asc")
                    PageQuery query) {
        return ApiResponse.page(catalog.list(query));
    }

    @GetMapping("/{code}")
    @Operation(summary = "One module with its direct and transitive dependencies")
    public ApiResponse<ModuleView> get(@PathVariable String code) {
        return ApiResponse.of(catalog.get(code));
    }

    public record DependencyCheckRequest(@NotEmpty @Size(max = 40) List<@NotBlank String> modules) {}

    @PostMapping("/dependency-check")
    @Operation(summary = "Check whether a set of modules can form a plan (PLT-015)")
    public ApiResponse<DependencyCheck> check(@Valid @RequestBody DependencyCheckRequest request) {
        return ApiResponse.of(catalog.check(request.modules()));
    }
}
