package com.hrms.identity.account.api;

import com.hrms.common.security.HrmsPrincipal;
import com.hrms.common.security.HrmsSecurity;
import com.hrms.common.security.RequiresPermission;
import com.hrms.common.web.ApiResponse;
import com.hrms.identity.account.application.InvitationService;
import com.hrms.identity.account.application.InvitationService.Caller;
import com.hrms.identity.account.application.InvitationService.InvitationSent;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/identity/invitations")
@Tag(name = "Invitations", description = "One-time links for invited users to set their first password")
public class InvitationController {

    private final InvitationService invitations;

    public InvitationController(InvitationService invitations) {
        this.invitations = invitations;
    }

    public record ResendRequest(@NotBlank @Email @Size(max = 254) String email) {}

    /**
     * Platform users (platform.tenant.update) can resend for any tenant, e.g. a new tenant's primary
     * admin; tenant admins (access.user.create) only inside their own tenant.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @RequiresPermission({"platform.tenant.update", "access.user.create"})
    @Operation(summary = "Send a new invitation link to a user who has not set a password yet; older links stop working")
    public ApiResponse<InvitationSent> resend(@Valid @RequestBody ResendRequest r) {
        HrmsPrincipal me = HrmsSecurity.currentUser().orElseThrow();
        return ApiResponse.of(invitations.resend(r.email(), new Caller(me.userId(), me.isPlatformUser(), me.tenantId())));
    }
}
