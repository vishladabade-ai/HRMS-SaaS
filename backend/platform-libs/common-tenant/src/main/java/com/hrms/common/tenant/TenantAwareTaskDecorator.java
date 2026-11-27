package com.hrms.common.tenant;

import java.util.UUID;
import org.springframework.core.task.TaskDecorator;

/** Carries the caller's tenant into {@code @Async} methods and Spring-managed executors. */
public class TenantAwareTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        UUID tenant = TenantContext.current().orElse(null);
        return () -> {
            UUID previous = TenantContext.current().orElse(null);
            if (tenant != null) {
                TenantContext.set(tenant);
            } else {
                TenantContext.clear();
            }
            try {
                runnable.run();
            } finally {
                TenantContext.restore(previous);
            }
        };
    }
}
