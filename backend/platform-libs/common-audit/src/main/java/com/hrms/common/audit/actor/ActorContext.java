package com.hrms.common.audit.actor;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Who is making the current change. Set per request by {@link ActorFilter} (from the gateway's
 * {@code X-User-Id} header until common-security sets it from the login token), and by jobs via
 * {@link #getAs}. When nobody is set, changes are attributed to {@link #SYSTEM}.
 */
public final class ActorContext {

    /** The actor recorded for scheduled jobs, migrations and other unattended work. */
    public static final UUID SYSTEM = new UUID(0L, 1L);

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private ActorContext() {}

    public static Optional<UUID> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static UUID currentOrSystem() {
        UUID actor = CURRENT.get();
        return actor != null ? actor : SYSTEM;
    }

    public static <T> T getAs(UUID actorId, Supplier<T> work) {
        UUID previous = CURRENT.get();
        CURRENT.set(actorId);
        try {
            return work.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    public static void runAs(UUID actorId, Runnable work) {
        getAs(actorId, () -> {
            work.run();
            return null;
        });
    }

    static void set(UUID actorId) {
        CURRENT.set(actorId);
    }

    static void clear() {
        CURRENT.remove();
    }
}
