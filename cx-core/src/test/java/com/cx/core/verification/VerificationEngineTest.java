package com.cx.core.verification;

import com.cx.core.policy.ScopeValidator;
import com.cx.core.task.FileTaskRepository;
import com.cx.core.task.Task;
import com.cx.core.task.TaskService;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VerificationEngineTest {

    @Test
    public void persistsPassedScopeVerificationReport() throws Exception {
        Path workspace = Files.createTempDirectory("cx-verification-pass-test");
        Task task = createTask(workspace);
        task.setScopeIncludes(Arrays.asList("src/main/java/order/**"));

        VerificationReport report = new VerificationEngine(new FileVerificationRepository(workspace)).verify(task,
                Arrays.<Verification>asList(new ScopeVerification(new ScopeValidator(), Arrays.asList(
                        "src/main/java/order/OrderService.java"))));

        assertTrue(report.isPassed());
        assertEquals("VRF-001", report.getId());
        assertEquals(VerificationStatus.PASS, report.getResults().get(0).getStatus());
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(task.getId())
                .resolve("verifications/VRF-001.yaml")));
    }

    @Test
    public void persistsFailedScopeVerificationReportWithViolations() throws Exception {
        Path workspace = Files.createTempDirectory("cx-verification-fail-test");
        Task task = createTask(workspace);
        task.setScopeIncludes(Arrays.asList("src/main/java/order/**"));

        VerificationReport report = new VerificationEngine(new FileVerificationRepository(workspace)).verify(task,
                Arrays.<Verification>asList(new ScopeVerification(new ScopeValidator(), Arrays.asList(
                        "src/main/java/order/OrderService.java",
                        "src/main/java/payment/PaymentService.java"))));

        assertFalse(report.isPassed());
        assertEquals(VerificationStatus.FAIL, report.getResults().get(0).getStatus());
        assertTrue(report.getResults().get(0).getMessage().contains("PaymentService.java"));
    }

    @Test
    public void classifiesUnexpectedVerificationExceptionAsExecutionFailure() throws Exception {
        Path workspace = Files.createTempDirectory("cx-verification-execution-failure-test");
        Task task = createTask(workspace);
        Verification brokenVerification = new Verification() {
            public String getName() {
                return "异常验证";
            }

            public VerificationResult verify(Task ignored) {
                throw new IllegalStateException("模拟异常");
            }
        };

        VerificationReport report = new VerificationEngine(new FileVerificationRepository(workspace)).verify(task,
                Arrays.asList(brokenVerification));

        assertFalse(report.isPassed());
        assertEquals(VerificationStatus.FAIL, report.getResults().get(0).getStatus());
        assertEquals(VerificationFailureType.EXECUTION, report.getResults().get(0).getFailureType());
        assertTrue(report.getResults().get(0).getMessage().contains("模拟异常"));
    }

    private Task createTask(Path workspace) {
        return new TaskService(new FileTaskRepository(workspace)).create("范围验证", "范围验证");
    }
}
