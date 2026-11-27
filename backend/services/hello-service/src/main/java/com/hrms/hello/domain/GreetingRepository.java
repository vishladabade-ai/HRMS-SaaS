package com.hrms.hello.domain;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface GreetingRepository extends JpaRepository<Greeting, UUID> {

    Optional<Greeting> findFirstByOrderByCreatedAtAsc();

    /** Name of the schema this service is connected to; proves database-per-service wiring. */
    @Query(value = "SELECT DATABASE()", nativeQuery = true)
    String currentDatabase();
}
