package com.hrms.common.security.testapp;

import com.hrms.common.audit.actor.ActorContext;
import com.hrms.common.security.HrmsSecurity;
import com.hrms.common.security.RequiresPermission;
import com.hrms.common.tenant.TenantContext;
import com.hrms.common.web.ApiResponse;
import java.util.Map;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
public class SecurityTestApplication {

    @RestController
    static class SecuredController {

        @GetMapping("/api/v1/secure/me")
        ApiResponse<Map<String, String>> me() {
            var user = HrmsSecurity.currentUser().orElseThrow();
            return ApiResponse.of(Map.of(
                    "user", user.userId().toString(),
                    "type", user.type().name(),
                    "tenantContext",
                            TenantContext.current().map(Object::toString).orElse("none"),
                    "actor", ActorContext.current().map(Object::toString).orElse("none")));
        }

        @RequiresPermission("corehr.employee.view")
        @GetMapping("/api/v1/secure/employees")
        ApiResponse<String> employees() {
            return ApiResponse.of("employee list");
        }

        @RequiresPermission({"payroll.run.approve", "payroll.run.view"})
        @GetMapping("/api/v1/secure/payroll")
        ApiResponse<String> payroll() {
            return ApiResponse.of("payroll");
        }

        @GetMapping("/api/public/ping")
        ApiResponse<String> ping() {
            return ApiResponse.of("pong");
        }
    }

    @RequiresPermission("platform.tenant.view")
    @RestController
    static class PlatformController {

        @GetMapping("/api/v1/platform-secure/tenants")
        ApiResponse<String> tenants() {
            return ApiResponse.of("tenants");
        }
    }
}
