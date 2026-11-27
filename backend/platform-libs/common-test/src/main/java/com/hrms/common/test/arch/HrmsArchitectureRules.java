package com.hrms.common.test.arch;

import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;

import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Rules every HRMS service follows. In each service:
 *
 * <pre>
 * &#64;AnalyzeClasses(packages = "com.hrms.corehr", importOptions = ImportOption.DoNotIncludeTests.class)
 * class ArchitectureTest {
 *     &#64;ArchTest static final ArchTests hrms = ArchTests.in(HrmsArchitectureRules.class);
 *     &#64;ArchTest static final ArchTests tenant = ArchTests.in(HrmsTenantArchitectureRules.class); // tenant services
 * }
 * </pre>
 *
 * Layers (package names): {@code api} → {@code application} → {@code domain}; {@code infrastructure}
 * implements technical concerns and is used by nobody but Spring.
 */
public final class HrmsArchitectureRules {

    @ArchTest
    public static final ArchRule LAYERS = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .optionalLayer("Api")
            .definedBy("..api..")
            .optionalLayer("Application")
            .definedBy("..application..")
            .optionalLayer("Domain")
            .definedBy("..domain..")
            .optionalLayer("Infrastructure")
            .definedBy("..infrastructure..")
            .whereLayer("Api")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Application")
            .mayOnlyBeAccessedByLayers("Api", "Infrastructure")
            .whereLayer("Domain")
            .mayOnlyBeAccessedByLayers("Application", "Infrastructure")
            .whereLayer("Infrastructure")
            .mayNotBeAccessedByAnyLayer();

    @ArchTest
    public static final ArchRule NO_FIELD_INJECTION = NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

    @ArchTest
    public static final ArchRule NO_JAVA_UTIL_LOGGING = NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;

    @ArchTest
    public static final ArchRule NO_STANDARD_STREAMS = NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;

    private HrmsArchitectureRules() {}
}
