package com.hrms.common.tenant.testapp;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NoteRepository extends JpaRepository<Note, UUID> {

    List<Note> findByText(String text);

    @Modifying
    @Query("update Note n set n.text = :text")
    int renameAll(@Param("text") String text);

    /** Deliberately broken: native SQL without tenant_id. The guard must stop it. */
    @Query(value = "select count(*) from note", nativeQuery = true)
    long unsafeCountAll();

    /** Native delete by id with no tenant: the guard must scope it to the caller's tenant. */
    @Modifying
    @Query(value = "delete from note where id = UUID_TO_BIN(:id)", nativeQuery = true)
    int nativeDeleteById(@Param("id") String id);

    /** Correct native SQL: scoped by tenant. */
    @Query(value = "select count(*) from note where tenant_id = UUID_TO_BIN(:tenant)", nativeQuery = true)
    long countForTenant(@Param("tenant") String tenant);
}
