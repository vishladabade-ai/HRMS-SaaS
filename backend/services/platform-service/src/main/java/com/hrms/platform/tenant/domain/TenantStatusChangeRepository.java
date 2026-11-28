package com.hrms.platform.tenant.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantStatusChangeRepository extends JpaRepository<TenantStatusChange, UUID> {

    List<TenantStatusChange> findByTenantIdOrderByChangedAtDesc(UUID tenantId);
}
