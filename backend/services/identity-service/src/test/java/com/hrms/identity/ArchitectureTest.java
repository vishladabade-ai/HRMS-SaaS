package com.hrms.identity;

import com.hrms.common.test.arch.HrmsArchitectureRules;
import com.hrms.common.test.arch.HrmsTenantArchitectureRules;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.junit.ArchTests;

@AnalyzeClasses(packages = "com.hrms.identity", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchTests HRMS = ArchTests.in(HrmsArchitectureRules.class);

    @ArchTest
    static final ArchTests TENANT = ArchTests.in(HrmsTenantArchitectureRules.class);
}
