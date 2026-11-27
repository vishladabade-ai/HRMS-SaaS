package com.hrms.common.tenant;

import com.hrms.common.web.error.ErrorCodes;
import com.hrms.common.web.error.Exceptions.BadRequestException;

/** Tenant-scoped work was attempted without a tenant. */
public class TenantMissingException extends BadRequestException {

    public TenantMissingException() {
        super(ErrorCodes.TENANT_REQUIRED, "A tenant is required for this request");
    }
}
