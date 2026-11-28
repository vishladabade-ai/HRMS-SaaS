package com.hrms.identity.account.domain;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByTenantIdIsNullAndCode(String code);

    Optional<Role> findByTenantIdAndCode(UUID tenantId, String code);
}
