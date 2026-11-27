package com.hrms.common.tenant;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The mandatory isolation test every service writes for each tenant-owned aggregate (test strategy,
 * "Mandatory tests"). Lives here, not in common-test, because it needs {@link TenantContext}.
 *
 * <pre>
 * Employee e = TenantContext.getAs(tenantA, () -&gt; service.create(...));
 * TenantIsolationCheck.assertOnlyVisibleTo(tenantA, tenantB, () -&gt; repository.findById(e.getId()));
 * </pre>
 *
 * A result counts as "visible" unless it is null, an empty Optional/Collection/Map, zero, or false.
 */
public final class TenantIsolationCheck {

    private TenantIsolationCheck() {}

    public static void assertOnlyVisibleTo(UUID owner, UUID other, Supplier<?> read) {
        if (owner.equals(other)) {
            throw new IllegalArgumentException("owner and other tenant must differ");
        }
        Object asOwner = TenantContext.getAs(owner, read);
        if (isEmpty(asOwner)) {
            throw new AssertionError("Data is not visible to its own tenant " + owner + " (got " + asOwner + ")");
        }
        Object asOther = TenantContext.getAs(other, read);
        if (!isEmpty(asOther)) {
            throw new AssertionError(
                    "TENANT ISOLATION BROKEN: tenant " + other + " can see data of tenant " + owner + ": " + asOther);
        }
    }

    static boolean isEmpty(Object result) {
        return switch (result) {
            case null -> true;
            case Optional<?> o -> o.isEmpty();
            case Collection<?> c -> c.isEmpty();
            case Map<?, ?> m -> m.isEmpty();
            case Number n -> n.longValue() == 0;
            case Boolean b -> !b;
            default -> false;
        };
    }
}
