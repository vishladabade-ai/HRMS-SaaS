package com.hrms.common.tenant;

import com.hrms.common.web.error.ErrorCodes;
import com.hrms.common.web.error.Exceptions.BadRequestException;

public class InvalidTenantException extends BadRequestException {

    public InvalidTenantException() {
        super(ErrorCodes.INVALID_TENANT, "Tenant identifier is not valid");
    }
}
