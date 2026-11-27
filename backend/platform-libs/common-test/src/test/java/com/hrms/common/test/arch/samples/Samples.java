package com.hrms.common.test.arch.samples;

import com.hrms.common.tenant.TenantSafeNativeQuery;
import org.springframework.data.jpa.repository.Query;

/** Sample repositories the tenant rules are tested against. */
public final class Samples {

    private Samples() {}

    public interface UnreviewedRepository {
        @Query(value = "select count(*) from employee", nativeQuery = true)
        long countAll();
    }

    public interface ReviewedMethodRepository {
        @TenantSafeNativeQuery(reason = "report")
        @Query(value = "select count(*) from employee where tenant_id = ?1", nativeQuery = true)
        long count(byte[] tenant);

        @Query("select count(e) from Employee e")
        long jpqlIsAlwaysFine();
    }

    @TenantSafeNativeQuery(reason = "whole repository reviewed")
    public interface ReviewedClassRepository {
        @Query(value = "select 1 from employee where tenant_id = ?1", nativeQuery = true)
        int ping(byte[] tenant);
    }
}
