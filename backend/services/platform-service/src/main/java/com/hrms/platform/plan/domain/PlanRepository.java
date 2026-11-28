package com.hrms.platform.plan.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlanRepository extends JpaRepository<Plan, UUID> {

    /** The version new tenants get for a plan code. */
    Optional<Plan> findFirstByCodeAndStatusOrderByPlanVersionDesc(String code, PlanStatus status);

    List<Plan> findAllByOrderByCodeAscPlanVersionDesc();

    @Query("select coalesce(max(p.planVersion), 0) from Plan p where p.code = :code")
    int latestVersion(@Param("code") String code);
}
