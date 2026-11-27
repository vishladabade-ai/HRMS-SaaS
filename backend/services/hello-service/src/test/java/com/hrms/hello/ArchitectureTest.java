package com.hrms.hello;

import com.hrms.common.test.arch.HrmsArchitectureRules;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.junit.ArchTests;

/** Shared HRMS rules (layering, no field injection, no System.out, no JUL). */
@AnalyzeClasses(packages = "com.hrms.hello", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchTests HRMS = ArchTests.in(HrmsArchitectureRules.class);
}
