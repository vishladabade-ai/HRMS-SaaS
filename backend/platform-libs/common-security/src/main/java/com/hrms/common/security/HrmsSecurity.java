package com.hrms.common.security;

import com.hrms.common.web.error.ErrorCodes;
import com.hrms.common.web.error.Exceptions.PermissionDeniedException;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Access to the current caller from application code. */
public final class HrmsSecurity {

    private HrmsSecurity() {}

    public static Optional<HrmsPrincipal> currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth instanceof HrmsAuthentication hrms ? Optional.of(hrms.getPrincipal()) : Optional.empty();
    }

    /** Throws 403 PERMISSION_DENIED unless the caller has at least one of {@code permissions}. */
    public static HrmsPrincipal requireAny(String... permissions) {
        HrmsPrincipal user = currentUser()
                .orElseThrow(() -> new PermissionDeniedException(ErrorCodes.PERMISSION_DENIED, "Not authenticated"));
        if (Arrays.stream(permissions).noneMatch(user::hasPermission)) {
            throw new PermissionDeniedException("Requires one of: " + String.join(", ", permissions));
        }
        return user;
    }
}
