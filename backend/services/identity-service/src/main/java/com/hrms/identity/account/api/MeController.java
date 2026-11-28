package com.hrms.identity.account.api;

import com.hrms.common.security.HrmsSecurity;
import com.hrms.common.web.ApiResponse;
import com.hrms.identity.account.application.AccountService;
import com.hrms.identity.account.application.AccountService.MeView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/identity")
@Tag(name = "Identity", description = "The signed-in user")
public class MeController {

    private final AccountService accounts;

    public MeController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/me")
    @Operation(summary = "Profile, roles and permissions of the signed-in user (current values, not the token's)")
    public ApiResponse<MeView> me() {
        return ApiResponse.of(
                accounts.me(HrmsSecurity.currentUser().orElseThrow().userId()));
    }
}
