package com.hrms.common.audit.testapp;

import com.hrms.common.tenant.TenantSafeNativeQuery;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PersonRepository extends JpaRepository<Person, UUID> {

    /** Restore screens need deleted rows, which @SQLRestriction hides from JPQL. */
    @TenantSafeNativeQuery(reason = "list soft-deleted rows for restore")
    @Query(
            value = "select count(*) from person where tenant_id = UUID_TO_BIN(:tenant) and deleted_at is not null",
            nativeQuery = true)
    long countDeleted(@Param("tenant") String tenant);
}
