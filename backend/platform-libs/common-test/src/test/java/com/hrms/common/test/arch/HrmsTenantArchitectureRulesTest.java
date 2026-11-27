package com.hrms.common.test.arch;

import static org.assertj.core.api.Assertions.assertThat;

import com.hrms.common.test.arch.samples.Samples;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.Test;

class HrmsTenantArchitectureRulesTest {

    private static EvaluationResult evaluate(Class<?>... classes) {
        JavaClasses imported = new ClassFileImporter().importClasses(classes);
        return HrmsTenantArchitectureRules.NATIVE_QUERIES_MUST_BE_REVIEWED.evaluate(imported);
    }

    @Test
    void unreviewedNativeQueryIsAViolation() {
        EvaluationResult result = evaluate(Samples.UnreviewedRepository.class);

        assertThat(result.hasViolation()).isTrue();
        assertThat(result.getFailureReport().getDetails())
                .anySatisfy(d -> assertThat(d).contains("countAll").contains("@TenantSafeNativeQuery"));
    }

    @Test
    void reviewedOnMethodOrClassAndJpqlPass() {
        EvaluationResult result =
                evaluate(Samples.ReviewedMethodRepository.class, Samples.ReviewedClassRepository.class);

        assertThat(result.hasViolation())
                .as(result.getFailureReport().toString())
                .isFalse();
    }
}
