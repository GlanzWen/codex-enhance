package com.cx.core.policy;

import com.cx.core.task.TaskScope;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ScopeValidatorTest {

    @Test
    public void allowsPathsMatchedByIncludeRules() {
        TaskScope scope = new TaskScope();
        scope.setInclude(Arrays.asList("src/main/java/order/**", "README.md"));

        ScopeValidationResult result = new ScopeValidator().validate(scope, Arrays.asList(
                "src/main/java/order/OrderService.java",
                "README.md"));

        assertTrue(result.isPassed());
        assertEquals(2, result.getAllowedPaths().size());
        assertTrue(result.getViolations().isEmpty());
    }

    @Test
    public void rejectsExcludedOrOutOfScopePaths() {
        TaskScope scope = new TaskScope();
        scope.setInclude(Arrays.asList("src/main/java/**"));
        scope.setExclude(Arrays.asList("src/main/java/payment/**"));

        ScopeValidationResult result = new ScopeValidator().validate(scope, Arrays.asList(
                "src/main/java/order/OrderService.java",
                "src/main/java/payment/PaymentService.java",
                "src/test/java/order/OrderServiceTest.java"));

        assertFalse(result.isPassed());
        assertEquals(Arrays.asList("src/main/java/order/OrderService.java"), result.getAllowedPaths());
        assertEquals(Arrays.asList(
                "src/main/java/payment/PaymentService.java",
                "src/test/java/order/OrderServiceTest.java"), result.getViolations());
    }

    @Test
    public void allowsAllPathsWhenNoIncludeRuleIsConfigured() {
        TaskScope scope = new TaskScope();
        scope.setExclude(Arrays.asList("**/*.pem"));

        ScopeValidationResult result = new ScopeValidator().validate(scope, Arrays.asList(
                "src/main/java/order/OrderService.java",
                "README.md",
                "secrets/production.pem"));

        assertFalse(result.isPassed());
        assertEquals(Arrays.asList("src/main/java/order/OrderService.java", "README.md"), result.getAllowedPaths());
        assertEquals(Arrays.asList("secrets/production.pem"), result.getViolations());
    }
}
