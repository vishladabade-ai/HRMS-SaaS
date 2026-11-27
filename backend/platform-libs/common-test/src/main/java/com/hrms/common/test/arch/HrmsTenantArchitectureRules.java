package com.hrms.common.test.arch;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

/**
 * Tenant-isolation rules (ADR 0001) for services with tenant data. Native SQL bypasses Hibernate's
 * tenant filter, so it is only allowed where a reviewer has signed it off with
 * {@code @TenantSafeNativeQuery}. (The runtime SQL guard is the second line of defence.)
 */
public final class HrmsTenantArchitectureRules {

    static final String TENANT_SAFE = "com.hrms.common.tenant.TenantSafeNativeQuery";
    static final String SPRING_DATA_QUERY = "org.springframework.data.jpa.repository.Query";

    @ArchTest
    public static final ArchRule NATIVE_QUERIES_MUST_BE_REVIEWED = methods()
            .that()
            .areAnnotatedWith(SPRING_DATA_QUERY)
            .should(beReviewedWhenNative())
            .allowEmptyShould(true);

    @ArchTest
    public static final ArchRule JDBC_ONLY_IN_REVIEWED_CLASSES = noClasses()
            .that()
            .areNotAnnotatedWith(TENANT_SAFE)
            .should()
            .dependOnClassesThat()
            .resideInAPackage("org.springframework.jdbc.core..")
            .as("JdbcTemplate may only be used in classes annotated @TenantSafeNativeQuery")
            .allowEmptyShould(true);

    private HrmsTenantArchitectureRules() {}

    private static ArchCondition<JavaMethod> beReviewedWhenNative() {
        return new ArchCondition<>("be annotated @TenantSafeNativeQuery (method or class) when nativeQuery = true") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                JavaAnnotation<JavaMethod> query = method.getAnnotationOfType(SPRING_DATA_QUERY);
                boolean nativeQuery =
                        query.get("nativeQuery").map(Boolean.TRUE::equals).orElse(false);
                if (!nativeQuery) {
                    return;
                }
                boolean reviewed =
                        method.isAnnotatedWith(TENANT_SAFE) || method.getOwner().isAnnotatedWith(TENANT_SAFE);
                if (!reviewed) {
                    events.add(SimpleConditionEvent.violated(
                            method, method.getFullName() + " runs native SQL without @TenantSafeNativeQuery"));
                }
            }
        };
    }
}
