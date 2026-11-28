package com.hrms.identity.account.domain;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantStateRepository extends JpaRepository<TenantState, UUID> {}
