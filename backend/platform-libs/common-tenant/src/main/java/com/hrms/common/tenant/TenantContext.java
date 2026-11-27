package com.hrms.common.tenant;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

/**
 * The tenant the current thread works for. Set by {@link TenantFilter} for HTTP requests, by Kafka
 * consumers from the event header (Sprint 2, common-events), and explicitly by background jobs via
 * {@link #callAs}. Always cleared at the end of the unit of work.
 */
public final class TenantContext {

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private TenantContext() {}

    public static Optional<UUID> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    /** The current tenant, or {@link TenantMissingException} (400 TENANT_REQUIRED). */
    public static UUID require() {
        UUID tenant = CURRENT.get();
        if (tenant == null) {
            throw new TenantMissingException();
        }
        return tenant;
    }

    /**
     * Binds {@code tenantId} until the returned scope is closed, then restores the previous tenant.
     * For framework filters (e.g. common-security setting the tenant from a validated token).
     */
    public static Scope bind(UUID tenantId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("tenantId must not be null");
        }
        UUID previous = CURRENT.get();
        CURRENT.set(tenantId);
        return () -> restore(previous);
    }

    /** Closing restores the previous tenant; never throws. */
    @FunctionalInterface
    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }

    static void set(UUID tenantId) {
        CURRENT.set(tenantId);
    }

    static void clear() {
        CURRENT.remove();
    }

    /** Runs {@code work} as {@code tenantId}, restoring the previous tenant afterwards. For jobs and consumers. */
    public static <T> T callAs(UUID tenantId, Callable<T> work) throws Exception {
        if (tenantId == null) {
            throw new IllegalArgumentException("tenantId must not be null");
        }
        UUID previous = CURRENT.get();
        CURRENT.set(tenantId);
        try {
            return work.call();
        } finally {
            restore(previous);
        }
    }

    /** Like {@link #callAs} for code that throws no checked exceptions. */
    public static <T> T getAs(UUID tenantId, Supplier<T> work) {
        try {
            return callAs(tenantId, work::get);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static void runAs(UUID tenantId, Runnable work) {
        try {
            callAs(tenantId, () -> {
                work.run();
                return null;
            });
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static void restore(UUID previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }
}
