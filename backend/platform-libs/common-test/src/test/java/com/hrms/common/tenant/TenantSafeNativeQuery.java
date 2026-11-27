package com.hrms.common.tenant;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Test-only stand-in with the same name as common-tenant's annotation (common-test must not depend
 * on common-tenant). The rules match it by fully qualified name, exactly as in real services.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface TenantSafeNativeQuery {
    String reason();
}
