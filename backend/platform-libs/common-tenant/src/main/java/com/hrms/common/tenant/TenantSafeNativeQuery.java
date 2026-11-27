package com.hrms.common.tenant;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a class or method allowed to run native SQL on tenant tables. The SQL must contain a
 * {@code tenant_id} predicate (the guard checks it at runtime) and the code needs a second reviewer.
 * An ArchUnit rule in common-test bans native queries everywhere else.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface TenantSafeNativeQuery {

    /** Why native SQL is needed here. */
    String reason();
}
