package com.hrms.common.test.db;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;

/** Skips (not fails) MySQL integration tests on machines with neither a configured server nor Docker. */
public class MySqlAvailableCondition implements ExecutionCondition {

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        return MySqlTestDatabase.isAvailable()
                ? ConditionEvaluationResult.enabled("MySQL available")
                : ConditionEvaluationResult.disabled("No MySQL: set HRMS_TEST_DB_URL or start Docker");
    }
}
