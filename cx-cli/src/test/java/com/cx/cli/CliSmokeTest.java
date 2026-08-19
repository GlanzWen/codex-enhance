package com.cx.cli;

import org.eclipse.jgit.api.Git;
import org.junit.Test;
import com.cx.core.task.FileTaskRepository;
import com.cx.core.task.Task;
import com.cx.core.task.TaskStatus;
import com.cx.common.FileSupport;
import com.cx.core.event.FileTaskEventRepository;
import com.cx.core.event.TaskEvent;
import com.cx.common.CxPaths;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CliSmokeTest {

    @Test
    public void taskCheckpointAndResumeCommandsWorkTogether() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("init").call();
        Files.write(workspace.resolve("README.md"), "hello cx\n".getBytes(StandardCharsets.UTF_8));

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "修复订单重复提交"));
        assertEquals(0, execute(workspace, "checkpoint"));

        CommandResult resume = executeWithOutput(workspace, "resume");

        assertEquals(0, resume.exitCode);
        assertTrue(resume.output.matches("(?s).*TASK-[0-9]{8}-001.*"));
        assertTrue(resume.output.contains("修复订单重复提交"));
        assertTrue(resume.output.contains("README.md"));
        assertTrue(resume.output.contains("Git 状态一致"));
    }

    @Test
    public void taskStoresIncludeAndExcludeScopeRules() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-task-scope-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task",
                "--include", "src/main/java/order/**",
                "--include", "README.md",
                "--exclude", "src/main/java/payment/**",
                "修复订单重复提交"));

        Task task = new FileTaskRepository(workspace).findCurrent();

        assertEquals(2, task.getScope().getInclude().size());
        assertTrue(task.getScope().getInclude().contains("src/main/java/order/**"));
        assertTrue(task.getScope().getInclude().contains("README.md"));
        assertEquals(1, task.getScope().getExclude().size());
        assertEquals("src/main/java/payment/**", task.getScope().getExclude().get(0));
    }

    @Test
    public void verifyPassesAndPersistsReportForInScopeChanges() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-verify-pass-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();
        Files.createDirectories(workspace.resolve("src/main/java/order"));
        Files.write(workspace.resolve("src/main/java/order/OrderService.java"),
                "class OrderService {}\n".getBytes(StandardCharsets.UTF_8));

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "--include", "src/main/java/order/**", "订单范围"));

        CommandResult verify = executeWithOutput(workspace, "verify");

        assertEquals(0, verify.exitCode);
        assertTrue(verify.output.contains("验证报告: VRF-001"));
        assertTrue(verify.output.contains("- PASS 环境: CX 目录已检测到"));
        assertTrue(verify.output.contains("- PASS Git: 已检测到"));
        assertTrue(verify.output.contains("- PASS 范围: 所有修改文件均在任务范围内"));
        assertTrue(verify.output.contains("总体: PASS"));
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(
                new FileTaskRepository(workspace).findCurrent().getId())
                .resolve("verifications/VRF-001.yaml")));
    }

    @Test
    public void verifyFailsWithNonZeroCodeAndPersistsReportForOutOfScopeChanges() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-verify-fail-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();
        Files.createDirectories(workspace.resolve("src/main/java/payment"));
        Files.write(workspace.resolve("src/main/java/payment/PaymentService.java"),
                "class PaymentService {}\n".getBytes(StandardCharsets.UTF_8));

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "--include", "src/main/java/order/**", "订单范围"));

        CommandResult verify = executeWithOutput(workspace, "verify");

        assertEquals(2, verify.exitCode);
        assertTrue(verify.output.contains("验证报告: VRF-001"));
        assertTrue(verify.output.contains("- FAIL 范围: 超出任务范围: src/main/java/payment/PaymentService.java"));
        assertTrue(verify.output.contains("总体: FAIL"));
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(
                new FileTaskRepository(workspace).findCurrent().getId())
                .resolve("verifications/VRF-001.yaml")));
    }

    @Test
    public void verifyReportsMissingCurrentTaskClearly() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-verify-no-task-test");

        assertEquals(0, execute(workspace, "init"));

        CommandResult verify = executeWithOutput(workspace, "verify");

        assertEquals(2, verify.exitCode);
        assertTrue(verify.output.contains("当前没有任务，无法 verify。"));
    }

    @Test
    public void verifyRunsConfiguredCompileAndTestCommandsAndPersistsFailure() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-verify-command-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "执行验证命令"));
        Files.write(workspace.resolve(".cx/config.yaml"), verificationCommandConfig().getBytes(StandardCharsets.UTF_8));

        CommandResult verify = executeWithOutput(workspace, "verify");

        assertEquals(2, verify.exitCode);
        assertTrue(verify.output.contains("- PASS 编译: 命令执行通过"));
        assertTrue(verify.output.contains("- FAIL 测试: 命令退出码: 1"));
        assertTrue(verify.output.contains("总体: FAIL"));
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(
                new FileTaskRepository(workspace).findCurrent().getId())
                .resolve("verifications/VRF-001.yaml")));
    }

    @Test
    public void verifySkipsDisabledCommandsWithoutFailingReport() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-verify-command-skip-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "跳过验证命令"));

        CommandResult verify = executeWithOutput(workspace, "verify");

        assertEquals(0, verify.exitCode);
        assertTrue(verify.output.contains("- SKIP 编译: 未启用"));
        assertTrue(verify.output.contains("- SKIP 测试: 未启用"));
        assertTrue(verify.output.contains("总体: PASS"));
    }

    @Test
    public void verifyFailsWhenEnabledCommandIsMissing() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-verify-command-missing-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "验证命令配置"));
        Files.write(workspace.resolve(".cx/config.yaml"), ("version: 1\n"
                + "verification:\n"
                + "  compile:\n"
                + "    enabled: true\n"
                + "    command: []\n"
                + "  test:\n"
                + "    enabled: false\n"
                + "    command: []\n").getBytes(StandardCharsets.UTF_8));

        CommandResult verify = executeWithOutput(workspace, "verify");

        assertEquals(2, verify.exitCode);
        assertTrue(verify.output.contains("- FAIL 编译: 已启用但未配置命令"));
        assertTrue(verify.output.contains("总体: FAIL"));
    }

    @Test
    public void verifyPersistsFailureWhenVerificationConfigIsMalformed() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-verify-config-invalid-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "验证配置错误"));
        Files.write(workspace.resolve(".cx/config.yaml"), ("version: 1\n"
                + "verification:\n"
                + "  compile: [\n").getBytes(StandardCharsets.UTF_8));

        CommandResult verify = executeWithOutput(workspace, "verify");

        assertEquals(2, verify.exitCode);
        assertTrue(verify.output.contains("- FAIL 编译: 验证执行失败:"));
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(
                new FileTaskRepository(workspace).findCurrent().getId())
                .resolve("verifications/VRF-001.yaml")));
    }

    @Test
    public void verifyUsesConfiguredTimeoutAndPersistsSafeFailureMetadata() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-verify-timeout-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "验证超时"));
        Files.write(workspace.resolve(".cx/config.yaml"), timeoutVerificationCommandConfig().getBytes(StandardCharsets.UTF_8));

        CommandResult verify = executeWithOutput(workspace, "verify");
        Path report = workspace.resolve(".cx/tasks").resolve(
                new FileTaskRepository(workspace).findCurrent().getId())
                .resolve("verifications/VRF-001.yaml");
        String reportContent = FileSupport.readString(report);

        assertEquals(2, verify.exitCode);
        assertTrue(verify.output.contains("- FAIL 编译: 命令执行超时: 1 秒"));
        assertTrue(reportContent.contains("timeoutSeconds: 1"));
        assertTrue(reportContent.contains("failureType: TIMEOUT"));
        assertTrue(!reportContent.contains("诊断输出"));
    }

    @Test
    public void verifyRejectsTimeoutOutsideSupportedRange() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-verify-invalid-timeout-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "验证无效超时"));
        Files.write(workspace.resolve(".cx/config.yaml"), invalidTimeoutVerificationCommandConfig().getBytes(StandardCharsets.UTF_8));

        CommandResult verify = executeWithOutput(workspace, "verify");
        Path report = workspace.resolve(".cx/tasks").resolve(
                new FileTaskRepository(workspace).findCurrent().getId())
                .resolve("verifications/VRF-001.yaml");
        String reportContent = FileSupport.readString(report);

        assertEquals(2, verify.exitCode);
        assertTrue(verify.output.contains("- FAIL 编译: 超时时间必须在 1 到 3600 秒之间"));
        assertTrue(reportContent.contains("failureType: INVALID_CONFIGURATION"));
        assertTrue(reportContent.contains("timeoutSeconds: 0"));
    }

    @Test
    public void verifyVerboseShowsRedactedCommandTailWithoutPersistingIt() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-verify-verbose-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "验证诊断输出"));
        Files.write(workspace.resolve(".cx/config.yaml"), verboseVerificationCommandConfig().getBytes(StandardCharsets.UTF_8));

        CommandResult verify = executeWithOutput(workspace, "verify", "--verbose");
        Path report = workspace.resolve(".cx/tasks").resolve(
                new FileTaskRepository(workspace).findCurrent().getId())
                .resolve("verifications/VRF-001.yaml");
        String reportContent = FileSupport.readString(report);

        assertEquals(2, verify.exitCode);
        assertTrue(verify.output.contains("诊断输出（测试）:"));
        assertTrue(verify.output.contains("错误详情"));
        assertTrue(verify.output.contains("token=***"));
        assertTrue(!verify.output.contains("token=secret-value"));
        assertTrue(!reportContent.contains("错误详情"));
        assertTrue(!reportContent.contains("secret-value"));
    }

    @Test
    public void checkpointCanBeListedShownAndSelectedForResume() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-checkpoint-select-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("init").call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "修复订单重复提交"));
        Files.write(workspace.resolve("README.md"), "hello cp1\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));
        Files.write(workspace.resolve("README.md"), "hello cp2\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(workspace.resolve("src/main/java/order"));
        Files.write(workspace.resolve("src/main/java/order/OrderService.java"), "class OrderService {}\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));

        CommandResult list = executeWithOutput(workspace, "checkpoint", "list");
        CommandResult show = executeWithOutput(workspace, "checkpoint", "show", "CP-001");
        CommandResult resume = executeWithOutput(workspace, "resume", "--checkpoint", "CP-001");

        assertEquals(0, list.exitCode);
        assertTrue(list.output.contains("CP-001"));
        assertTrue(list.output.contains("CP-002"));
        assertEquals(0, show.exitCode);
        assertTrue(show.output.contains("Checkpoint: CP-001"));
        assertTrue(show.output.contains("MODIFY README.md"));
        assertTrue(show.output.contains("diff --git a/README.md b/README.md"));
        assertEquals(0, resume.exitCode);
        assertTrue(resume.output.contains("Checkpoint ID: CP-001"));
        assertTrue(resume.output.contains("Git 状态不一致"));
    }

    @Test
    public void checkpointIdRejectsInvalidPathLikeInput() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-checkpoint-id-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("init").call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "修复订单重复提交"));
        Files.write(workspace.resolve("README.md"), "hello cp1\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));

        CommandResult resume = executeWithOutput(workspace, "resume", "--checkpoint", "../CP-001");

        assertEquals(2, resume.exitCode);
        assertTrue(resume.output.contains("checkpoint 不存在: ../CP-001"));
    }

    @Test
    public void restoreCanDryRunAndApplyCheckpointPatch() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-restore-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("init").call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "修复订单重复提交"));
        Files.write(workspace.resolve("README.md"), "hello restored\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));

        CommandResult dryRun = executeWithOutput(workspace, "restore", "--checkpoint", "CP-001");

        assertEquals(0, dryRun.exitCode);
        assertTrue(dryRun.output.contains("Patch 预检通过"));
        assertEquals("hello\n", new String(Files.readAllBytes(workspace.resolve("README.md")), StandardCharsets.UTF_8));

        CommandResult apply = executeWithOutput(workspace, "restore", "--checkpoint", "CP-001", "--apply");

        assertEquals(0, apply.exitCode);
        assertTrue(apply.output.contains("Patch 已应用"));
        assertEquals("hello restored\n", new String(Files.readAllBytes(workspace.resolve("README.md")), StandardCharsets.UTF_8));
    }

    @Test
    public void restoreApplyCreatesPreRestoreCheckpointAndCanRollback() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-restore-rollback-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("init").call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "修复订单重复提交"));
        Files.write(workspace.resolve("README.md"), "hello target\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));

        CommandResult apply = executeWithOutput(workspace, "restore", "--checkpoint", "CP-001", "--apply");

        assertEquals(0, apply.exitCode);
        assertTrue(apply.output.contains("恢复前 Checkpoint 已创建: CP-002"));
        assertEquals("hello target\n", new String(Files.readAllBytes(workspace.resolve("README.md")), StandardCharsets.UTF_8));

        CommandResult showPreRestore = executeWithOutput(workspace, "checkpoint", "show", "CP-002");

        assertEquals(0, showPreRestore.exitCode);
        assertTrue(showPreRestore.output.contains("类型: 恢复前"));

        CommandResult rollback = executeWithOutput(workspace, "restore", "rollback");

        assertEquals(0, rollback.exitCode);
        assertTrue(rollback.output.contains("恢复已回滚: RST-001"));
        assertEquals("hello\n", new String(Files.readAllBytes(workspace.resolve("README.md")), StandardCharsets.UTF_8));
    }

    @Test
    public void rollbackRefusesToOverwriteFilesChangedAfterRestore() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-restore-rollback-conflict-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("init").call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "修复订单重复提交"));
        Files.write(workspace.resolve("README.md"), "hello target\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "restore", "--checkpoint", "CP-001", "--apply"));
        Files.write(workspace.resolve("README.md"), "hello changed after restore\n".getBytes(StandardCharsets.UTF_8));

        CommandResult rollback = executeWithOutput(workspace, "restore", "rollback");

        assertEquals(2, rollback.exitCode);
        assertTrue(rollback.output.contains("回滚已拒绝，以下文件在恢复后发生变化"));
        assertTrue(rollback.output.contains("README.md"));
        assertEquals("hello changed after restore\n", new String(Files.readAllBytes(workspace.resolve("README.md")), StandardCharsets.UTF_8));
    }

    @Test
    public void checkpointDiffShowsChangedFilesAndPatchDifference() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-checkpoint-diff-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("init").call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "修复订单重复提交"));
        Files.write(workspace.resolve("README.md"), "hello cp1\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));
        Files.write(workspace.resolve("README.md"), "hello cp2\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(workspace.resolve("src/main/java/order"));
        Files.write(workspace.resolve("src/main/java/order/OrderService.java"), "class OrderService {}\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));

        CommandResult diff = executeWithOutput(workspace, "checkpoint", "diff", "CP-001", "CP-002");

        assertEquals(0, diff.exitCode);
        assertTrue(diff.output.contains("Checkpoint 对比: CP-001 -> CP-002"));
        assertTrue(diff.output.contains("仅在 CP-002"));
        assertTrue(diff.output.contains("ADD src/main/java/order/OrderService.java"));
        assertTrue(diff.output.contains("Patch 内容: 不同"));
    }

    @Test
    public void restoreDryRunReportsCandidateConflictFiles() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-restore-conflict-report-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("init").call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "修复订单重复提交"));
        Files.write(workspace.resolve("README.md"), "hello checkpoint\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));
        Files.write(workspace.resolve("README.md"), "hello conflicting workspace\n".getBytes(StandardCharsets.UTF_8));

        CommandResult dryRun = executeWithOutput(workspace, "restore", "--checkpoint", "CP-001");

        assertEquals(2, dryRun.exitCode);
        assertTrue(dryRun.output.contains("Patch 预检失败: CP-001"));
        assertTrue(dryRun.output.contains("README.md"));
        assertTrue(dryRun.output.contains("原因:"));
        assertEquals("hello conflicting workspace\n", new String(Files.readAllBytes(workspace.resolve("README.md")), StandardCharsets.UTF_8));
    }

    @Test
    public void restoreHistoryCanBeListedAndShownWithoutFileContents() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-restore-history-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("init").call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "修复订单重复提交"));
        Files.write(workspace.resolve("README.md"), "hello target\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "restore", "--checkpoint", "CP-001", "--apply"));

        CommandResult list = executeWithOutput(workspace, "restore", "list");
        CommandResult show = executeWithOutput(workspace, "restore", "show", "RST-001");

        assertEquals(0, list.exitCode);
        assertTrue(list.output.contains("恢复事务列表"));
        assertTrue(list.output.contains("RST-001"));
        assertTrue(list.output.contains("APPLIED"));
        assertEquals(0, show.exitCode);
        assertTrue(show.output.contains("恢复事务: RST-001"));
        assertTrue(show.output.contains("来源 checkpoint: CP-001"));
        assertTrue(show.output.contains("README.md"));
        assertTrue(show.output.contains("恢复后 SHA-256:"));
        assertTrue(!show.output.contains("hello\n"));
    }

    @Test
    public void rollbackCanSelectAnOlderRestoreTransaction() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-restore-selective-rollback-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        Files.write(workspace.resolve("second.txt"), "base\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").addFilepattern("second.txt").call();
        git.commit().setMessage("init").call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "修复订单重复提交"));
        Files.write(workspace.resolve("README.md"), "hello cp1\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "restore", "--checkpoint", "CP-001", "--apply"));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("record first restore").call();

        Files.write(workspace.resolve("second.txt"), "second cp2\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));
        Files.write(workspace.resolve("second.txt"), "base\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "restore", "--checkpoint", "CP-003", "--apply"));

        CommandResult rollback = executeWithOutput(workspace, "restore", "rollback", "--restore", "RST-001");

        assertEquals(0, rollback.exitCode);
        assertTrue(rollback.output.contains("恢复已回滚: RST-001"));
        assertEquals("hello\n", new String(Files.readAllBytes(workspace.resolve("README.md")), StandardCharsets.UTF_8));
        assertEquals("second cp2\n", new String(Files.readAllBytes(workspace.resolve("second.txt")), StandardCharsets.UTF_8));

        CommandResult rollbackLatest = executeWithOutput(workspace, "restore", "rollback");

        assertEquals(0, rollbackLatest.exitCode);
        assertTrue(rollbackLatest.output.contains("恢复已回滚: RST-002"));
        assertEquals("base\n", new String(Files.readAllBytes(workspace.resolve("second.txt")), StandardCharsets.UTF_8));
    }

    @Test
    public void rollbackRejectsUnknownOrChangedSelectedRestore() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-restore-selected-guard-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("init").call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "修复订单重复提交"));
        CommandResult unknown = executeWithOutput(workspace, "restore", "rollback", "--restore", "RST-999");
        assertEquals(2, unknown.exitCode);
        assertTrue(unknown.output.contains("恢复事务不存在: RST-999"));

        Files.write(workspace.resolve("README.md"), "hello target\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "checkpoint"));
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(0, execute(workspace, "restore", "--checkpoint", "CP-001", "--apply"));
        Files.write(workspace.resolve("README.md"), "hello changed\n".getBytes(StandardCharsets.UTF_8));

        CommandResult changed = executeWithOutput(workspace, "restore", "rollback", "--restore", "RST-001");

        assertEquals(2, changed.exitCode);
        assertTrue(changed.output.contains("回滚已拒绝，以下文件在恢复后发生变化"));
        assertTrue(changed.output.contains("README.md"));
        assertEquals("hello changed\n", new String(Files.readAllBytes(workspace.resolve("README.md")), StandardCharsets.UTF_8));
    }

    @Test
    public void contextCommandsPersistListAndBuildTaskScopedOutput() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-context-command-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "恢复上下文"));
        assertEquals(0, execute(workspace, "context", "add", "--type", "CONSTRAINT", "--priority", "2",
                "--source", "manual", "保持 JDK8 兼容"));
        assertEquals(0, execute(workspace, "context", "add", "--type", "TEST", "--priority", "6",
                "补充回归测试"));

        CommandResult list = executeWithOutput(workspace, "context", "list");
        CommandResult build = executeWithOutput(workspace, "context", "build", "--max-chars", "12000");
        String taskId = new FileTaskRepository(workspace).findCurrent().getId();

        assertEquals(0, list.exitCode);
        assertTrue(list.output.contains("CTX-001"));
        assertTrue(list.output.contains("CTX-002"));
        assertTrue(list.output.contains("保持 JDK8 兼容"));
        assertEquals(0, build.exitCode);
        assertTrue(build.output.contains("任务 ID: " + taskId));
        assertTrue(build.output.contains("## 任务补充上下文"));
        assertTrue(build.output.contains("## 补充上下文预算"));
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(taskId).resolve("context/CTX-001.yaml")));
    }

    @Test
    public void contextCommandsRejectInvalidInputWithoutWritingFiles() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-context-invalid-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "校验上下文参数"));
        CommandResult invalidPriority = executeWithOutput(workspace, "context", "add", "--type", "TEST",
                "--priority", "10", "内容");
        CommandResult blankSource = executeWithOutput(workspace, "context", "add", "--type", "TEST",
                "--priority", "2", "--source", "  ", "内容");
        CommandResult blankContent = executeWithOutput(workspace, "context", "add", "--type", "TEST",
                "--priority", "2", " ");
        CommandResult invalidBudget = executeWithOutput(workspace, "context", "build", "--max-chars", "0");
        Path contextDir = workspace.resolve(".cx/tasks").resolve(
                new FileTaskRepository(workspace).findCurrent().getId()).resolve("context");

        assertEquals(2, invalidPriority.exitCode);
        assertTrue(invalidPriority.output.contains("上下文优先级必须在 0 到 9 之间"));
        assertEquals(2, blankSource.exitCode);
        assertTrue(blankSource.output.contains("上下文来源不能为空"));
        assertEquals(2, blankContent.exitCode);
        assertTrue(blankContent.output.contains("上下文内容不能为空"));
        assertEquals(2, invalidBudget.exitCode);
        assertTrue(invalidBudget.output.contains("上下文字符预算必须在 1 到 100000 之间"));
        assertTrue(!Files.exists(contextDir));
    }

    @Test
    public void decisionCommandsPersistAndListCurrentTaskDecisions() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-decision-command-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "记录技术决策"));
        assertEquals(0, execute(workspace, "decision", "add", "--topic", "幂等方案", "--reason", "复用组件",
                "--alternative", "唯一索引", "采用 Redis Lua"));

        CommandResult list = executeWithOutput(workspace, "decision", "list");
        String taskId = new FileTaskRepository(workspace).findCurrent().getId();

        assertEquals(0, list.exitCode);
        assertTrue(list.output.contains("DEC-001 [ACTIVE] 幂等方案"));
        assertTrue(list.output.contains("决定: 采用 Redis Lua"));
        assertTrue(list.output.contains("- 复用组件"));
        assertTrue(list.output.contains("- 唯一索引"));
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(taskId).resolve("decisions/DEC-001.yaml")));
    }

    @Test
    public void decisionCommandsRejectBlankTopicAndMissingTask() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-decision-invalid-test");
        CommandResult missingTask = executeWithOutput(workspace, "decision", "list");

        assertEquals(2, missingTask.exitCode);
        assertTrue(missingTask.output.contains("当前没有任务，无法查看决策。"));
        assertTrue(!Files.exists(workspace.resolve(".cx/tasks")));

        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();
        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "校验决策参数"));
        CommandResult blankTopic = executeWithOutput(workspace, "decision", "add", "--topic", "  ", "采用方案");

        assertEquals(2, blankTopic.exitCode);
        assertTrue(blankTopic.output.contains("决策主题不能为空"));
        assertTrue(!Files.exists(workspace.resolve(".cx/tasks").resolve(
                new FileTaskRepository(workspace).findCurrent().getId()).resolve("decisions")));
    }

    @Test
    public void resumeIncludesBudgetedContextAndDecision() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-resume-context-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "恢复上下文"));
        assertEquals(0, execute(workspace, "checkpoint"));
        assertEquals(0, execute(workspace, "context", "add", "--type", "CONSTRAINT", "--priority", "2",
                "保持 JDK8 兼容"));
        assertEquals(0, execute(workspace, "decision", "add", "--topic", "构建策略", "使用 Maven package"));

        CommandResult resume = executeWithOutput(workspace, "resume");

        assertEquals(0, resume.exitCode);
        assertTrue(resume.output.contains("DEC-001"));
        assertTrue(resume.output.contains("保持 JDK8 兼容"));
        assertTrue(resume.output.contains("## 补充上下文预算"));
        assertTrue(resume.output.contains("Git 状态一致"));
    }

    @Test
    public void taskUpdatePersistsStateRecordsSafeEventAndFeedsCheckpointResume() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-task-update-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "更新任务状态"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "ANALYZING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "PLANNING"));

        CommandResult update = executeWithOutput(workspace, "task", "update",
                "--status", "implementing",
                "--current-step", "实现 task update 命令",
                "--next-action", "执行 V1.3 回归测试");
        Task task = new FileTaskRepository(workspace).findCurrent();
        List<TaskEvent> events = new FileTaskEventRepository(workspace).list(task.getId());
        TaskEvent updateEvent = events.get(3);
        CommandResult status = executeWithOutput(workspace, "status");

        assertEquals(0, update.exitCode);
        assertTrue(update.output.contains("任务已更新"));
        assertEquals(TaskStatus.IMPLEMENTING, task.getStatus());
        assertEquals("实现 task update 命令", task.getCurrentStep());
        assertEquals("执行 V1.3 回归测试", task.getNextAction());
        assertEquals(4, events.size());
        assertEquals("TASK_UPDATED", updateEvent.getType().name());
        assertEquals(task.getId(), updateEvent.getReferenceId());
        assertTrue(updateEvent.getSummary().contains("IMPLEMENTING"));
        assertTrue(!updateEvent.getSummary().contains("实现 task update 命令"));
        assertTrue(!updateEvent.getSummary().contains("执行 V1.3 回归测试"));
        assertEquals(0, status.exitCode);
        assertTrue(status.output.contains("状态: IMPLEMENTING"));
        assertTrue(status.output.contains("当前步骤: 实现 task update 命令"));
        assertTrue(status.output.contains("下一步动作: 执行 V1.3 回归测试"));

        assertEquals(0, execute(workspace, "checkpoint"));
        CommandResult resume = executeWithOutput(workspace, "resume");
        CommandResult check = executeWithOutput(workspace, "history", "--check");

        assertEquals(0, resume.exitCode);
        assertTrue(resume.output.contains("状态: IMPLEMENTING"));
        assertTrue(resume.output.contains("当前步骤: 实现 task update 命令"));
        assertTrue(resume.output.contains("下一步动作: 执行 V1.3 回归测试"));
        assertEquals(0, check.exitCode);
        assertTrue(check.output, check.output.contains("有效事件: 6"));
    }

    @Test
    public void taskUpdateRejectsIllegalStatusTransitionWithoutChangingTaskOrHistory() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-task-transition-invalid-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "状态迁移保护"));
        Task task = new FileTaskRepository(workspace).findCurrent();
        Path taskFile = CxPaths.taskDir(workspace, task.getId()).resolve("task.yaml");
        Path historyFile = CxPaths.eventsFile(workspace, task.getId());
        String taskBefore = FileSupport.readString(taskFile);
        String historyBefore = FileSupport.readString(historyFile);

        CommandResult invalid = executeWithOutput(workspace, "task", "update", "--status", "COMPLETED");

        assertEquals(2, invalid.exitCode);
        assertTrue(invalid.output.contains("不允许任务状态迁移: CREATED -> COMPLETED"));
        assertEquals(taskBefore, FileSupport.readString(taskFile));
        assertEquals(historyBefore, FileSupport.readString(historyFile));
    }

    @Test
    public void taskUpdateAllowsLifecycleReworkPauseFailureRecoveryAndSameStatus() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-task-transition-allowed-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "状态迁移路径"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "ANALYZING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "PLANNING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "IMPLEMENTING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "TESTING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "REVIEWING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "IMPLEMENTING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "PAUSED"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "TESTING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "FAILED"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "ANALYZING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "ANALYZING",
                "--current-step", "重新分析失败原因"));

        Task task = new FileTaskRepository(workspace).findCurrent();
        assertEquals(TaskStatus.ANALYZING, task.getStatus());
        assertEquals("重新分析失败原因", task.getCurrentStep());
    }

    @Test
    public void taskUpdateRejectsLeavingCompletedWithoutChangingTaskOrHistory() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-task-transition-completed-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "完成态保护"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "ANALYZING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "PLANNING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "IMPLEMENTING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "TESTING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "REVIEWING"));
        assertEquals(0, execute(workspace, "task", "update", "--status", "COMPLETED"));
        Task task = new FileTaskRepository(workspace).findCurrent();
        Path taskFile = CxPaths.taskDir(workspace, task.getId()).resolve("task.yaml");
        Path historyFile = CxPaths.eventsFile(workspace, task.getId());
        String taskBefore = FileSupport.readString(taskFile);
        String historyBefore = FileSupport.readString(historyFile);

        CommandResult invalid = executeWithOutput(workspace, "task", "update", "--status", "IMPLEMENTING");

        assertEquals(2, invalid.exitCode);
        assertTrue(invalid.output.contains("不允许任务状态迁移: COMPLETED -> IMPLEMENTING"));
        assertEquals(taskBefore, FileSupport.readString(taskFile));
        assertEquals(historyBefore, FileSupport.readString(historyFile));
    }

    @Test
    public void taskUpdateRejectsInvalidArgumentsWithoutChangingTaskOrHistory() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-task-update-invalid-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "保护任务数据"));
        Task task = new FileTaskRepository(workspace).findCurrent();
        Path taskFile = CxPaths.taskDir(workspace, task.getId()).resolve("task.yaml");
        Path historyFile = CxPaths.eventsFile(workspace, task.getId());
        String taskBefore = FileSupport.readString(taskFile);
        String historyBefore = FileSupport.readString(historyFile);

        CommandResult noArguments = executeWithOutput(workspace, "task", "update");
        CommandResult invalidStatus = executeWithOutput(workspace, "task", "update", "--status", "UNKNOWN");
        CommandResult blankStep = executeWithOutput(workspace, "task", "update", "--current-step", "  ");
        CommandResult blankNextAction = executeWithOutput(workspace, "task", "update", "--next-action", "  ");

        assertEquals(2, noArguments.exitCode);
        assertTrue(noArguments.output.contains("至少提供一个更新参数"));
        assertEquals(2, invalidStatus.exitCode);
        assertTrue(invalidStatus.output.contains("不支持的任务状态: UNKNOWN"));
        assertEquals(2, blankStep.exitCode);
        assertTrue(blankStep.output.contains("当前步骤不能为空"));
        assertEquals(2, blankNextAction.exitCode);
        assertTrue(blankNextAction.output.contains("下一步动作不能为空"));
        assertEquals(taskBefore, FileSupport.readString(taskFile));
        assertEquals(historyBefore, FileSupport.readString(historyFile));
    }

    @Test
    public void versionAndHelpExposeV14TaskUpdate() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-v14-version-test");

        CommandResult version = executeWithOutput(workspace, "--version");
        CommandResult help = executeWithOutput(workspace, "--help");
        CommandResult historyHelp = executeWithOutput(workspace, "history", "--help");
        CommandResult taskUpdateHelp = executeWithOutput(workspace, "task", "update", "--help");

        assertEquals(0, version.exitCode);
        assertEquals("1.4.0" + System.lineSeparator(), version.output);
        assertEquals(0, help.exitCode);
        assertTrue(help.output.contains("context"));
        assertTrue(help.output.contains("decision"));
        assertTrue(help.output.contains("task"));
        assertTrue(help.output.contains("resume"));
        assertTrue(help.output.contains("history"));
        assertEquals(0, historyHelp.exitCode);
        assertTrue(historyHelp.output.contains("--check"));
        assertEquals(0, taskUpdateHelp.exitCode);
        assertTrue(taskUpdateHelp.output.contains("--status"));
        assertTrue(taskUpdateHelp.output.contains("--current-step"));
        assertTrue(taskUpdateHelp.output.contains("--next-action"));
    }

    @Test
    public void historyListsTaskEventsWithoutRawContextContent() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-history-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "查询事件历史"));
        assertEquals(0, execute(workspace, "context", "add", "--type", "CONSTRAINT", "--priority", "2",
                "不要把这个敏感内容复制到事件摘要"));
        assertEquals(0, execute(workspace, "decision", "add", "--topic", "构建策略",
                "使用 Maven package"));
        assertEquals(0, execute(workspace, "checkpoint"));
        assertEquals(0, execute(workspace, "resume"));
        assertEquals(0, execute(workspace, "verify"));

        CommandResult history = executeWithOutput(workspace, "history");
        CommandResult limited = executeWithOutput(workspace, "history", "--limit", "2");

        assertEquals(0, history.exitCode);
        assertTrue(history.output.contains("TASK_CREATED"));
        assertTrue(history.output.contains("CONTEXT_ADDED"));
        assertTrue(history.output.contains("DECISION_ADDED"));
        assertTrue(history.output.contains("CHECKPOINT_CREATED"));
        assertTrue(history.output.contains("RESUME_GENERATED"));
        assertTrue(history.output.contains("VERIFICATION_COMPLETED"));
        assertTrue(history.output.contains("EVT-001"));
        assertTrue(history.output.contains("EVT-006"));
        assertTrue(!history.output.contains("不要把这个敏感内容复制到事件摘要"));
        assertEquals(0, limited.exitCode);
        assertTrue(!limited.output.contains("EVT-001"));
        assertTrue(limited.output.contains("EVT-005"));
        assertTrue(limited.output.contains("EVT-006"));
        assertTrue(Files.exists(workspace.resolve(".cx/tasks")
                .resolve(new FileTaskRepository(workspace).findCurrent().getId())
                .resolve("history/events.jsonl")));
    }

    @Test
    public void historyFiltersByTypeReferenceTimeAndSupportsJsonOutput() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-history-filter-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "筛选事件历史"));
        assertEquals(0, execute(workspace, "context", "add", "--type", "CONSTRAINT", "--priority", "2", "约束摘要"));
        assertEquals(0, execute(workspace, "decision", "add", "--topic", "构建策略", "使用离线构建"));
        assertEquals(0, execute(workspace, "checkpoint"));

        String taskId = new FileTaskRepository(workspace).findCurrent().getId();
        List<TaskEvent> allEvents = new FileTaskEventRepository(workspace).list(taskId);
        long firstEventTime = allEvents.get(0).getTimestamp();
        long checkpointTime = allEvents.get(allEvents.size() - 1).getTimestamp();

        CommandResult json = executeWithOutput(workspace, "history",
                "--type", "CONTEXT_ADDED", "--type", "DECISION_ADDED", "--json");
        CommandResult reference = executeWithOutput(workspace, "history",
                "--reference", "CP-001", "--since", String.valueOf(checkpointTime),
                "--until", String.valueOf(checkpointTime), "--json");
        CommandResult limited = executeWithOutput(workspace, "history", "--limit", "1", "--json");

        assertEquals(0, json.exitCode);
        assertTrue(json.output.startsWith("["));
        assertTrue(json.output.contains("\"type\":\"CONTEXT_ADDED\""));
        assertTrue(json.output.contains("\"type\":\"DECISION_ADDED\""));
        assertTrue(!json.output.contains("CHECKPOINT_CREATED"));
        assertTrue(!json.output.contains("约束摘要"));
        assertEquals(0, reference.exitCode);
        assertTrue(reference.output.contains("\"referenceId\":\"CP-001\""));
        assertTrue(reference.output.contains("CHECKPOINT_CREATED"));
        assertEquals(0, limited.exitCode);
        assertTrue(limited.output.contains("CHECKPOINT_CREATED"));
        assertTrue(firstEventTime <= checkpointTime);
    }

    @Test
    public void historyRejectsInvalidFilterArguments() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-history-filter-invalid-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "校验事件筛选参数"));

        CommandResult invalidType = executeWithOutput(workspace, "history", "--type", "NOT_A_TYPE");
        CommandResult invalidRange = executeWithOutput(workspace, "history", "--since", "20", "--until", "10");

        assertEquals(2, invalidType.exitCode);
        assertTrue(invalidType.output.contains("不支持的事件类型: NOT_A_TYPE"));
        assertEquals(2, invalidRange.exitCode);
        assertTrue(invalidRange.output.contains("since 不能大于 until"));
    }

    @Test
    public void historyExportsFilteredJsonWithoutChangingSourceLog() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-history-export-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "导出事件历史"));
        assertEquals(0, execute(workspace, "context", "add", "--type", "CONSTRAINT", "--priority", "2",
                "导出时不应改变源日志"));
        assertEquals(0, execute(workspace, "checkpoint"));

        String taskId = new FileTaskRepository(workspace).findCurrent().getId();
        Path source = CxPaths.eventsFile(workspace, taskId);
        String sourceBefore = FileSupport.readString(source);
        Path export = workspace.resolve("exports/history/events.json");

        CommandResult result = executeWithOutput(workspace, "history", "--type", "CHECKPOINT_CREATED",
                "--json", "--output", "exports/history/events.json");

        assertEquals(0, result.exitCode);
        assertTrue(result.output.startsWith("["));
        assertTrue(result.output.contains("CHECKPOINT_CREATED"));
        assertTrue(Files.exists(export));
        assertEquals(result.output.trim(), FileSupport.readString(export).trim());
        assertEquals(sourceBefore, FileSupport.readString(source));
        assertEquals(3, Files.readAllLines(source, StandardCharsets.UTF_8).size());
    }

    @Test
    public void historyRejectsOutputWithoutJsonAndSourceLogOverwrite() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-history-export-invalid-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "校验事件导出"));
        String taskId = new FileTaskRepository(workspace).findCurrent().getId();
        String sourcePath = CxPaths.eventsFile(workspace, taskId).toString();

        CommandResult missingJson = executeWithOutput(workspace, "history", "--output", "history.json");
        CommandResult sourceOverwrite = executeWithOutput(workspace, "history", "--json", "--output", sourcePath);

        assertEquals(2, missingJson.exitCode);
        assertTrue(missingJson.output.contains("--output 必须与 --json 一起使用"));
        assertEquals(2, sourceOverwrite.exitCode);
        assertTrue(sourceOverwrite.output.contains("不能覆盖事件源文件"));
    }

    @Test
    public void historyRejectsOutputSymlinkThatTargetsSourceLog() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-history-export-symlink-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "校验事件导出链接"));
        String taskId = new FileTaskRepository(workspace).findCurrent().getId();
        Path source = CxPaths.eventsFile(workspace, taskId);
        Path sourceLink = workspace.resolve("events-source-link.jsonl");
        Files.createSymbolicLink(sourceLink, source);

        CommandResult result = executeWithOutput(workspace, "history", "--json", "--output",
                "events-source-link.jsonl");

        assertEquals(2, result.exitCode);
        assertTrue(result.output.contains("不能覆盖事件源文件"));
    }

    @Test
    public void historyChecksWellFormedEventLog() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-history-check-valid-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "校验事件日志"));

        CommandResult result = executeWithOutput(workspace, "history", "--check");

        assertEquals(0, result.exitCode);
        assertTrue(result.output.contains("事件历史校验通过"));
        assertTrue(result.output.contains("有效事件: 1"));
    }

    @Test
    public void historyCheckReportsCorruptionWithoutChangingSourceLog() throws Exception {
        Path workspace = Files.createTempDirectory("cx-cli-history-check-invalid-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        git.commit().setMessage("init").setAllowEmpty(true).call();

        assertEquals(0, execute(workspace, "init"));
        assertEquals(0, execute(workspace, "task", "校验损坏事件日志"));
        String taskId = new FileTaskRepository(workspace).findCurrent().getId();
        Path source = CxPaths.eventsFile(workspace, taskId);
        Files.write(source, "{\"id\":\"不应输出的内容".getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.APPEND);
        String sourceBefore = FileSupport.readString(source);

        CommandResult invalid = executeWithOutput(workspace, "history", "--check");
        CommandResult incompatible = executeWithOutput(workspace, "history", "--check", "--json");

        assertEquals(2, invalid.exitCode);
        assertTrue(invalid.output.contains("事件历史校验失败"));
        assertTrue(invalid.output.contains("第 2 行: JSON 格式无效"));
        assertTrue(!invalid.output.contains("不应输出的内容"));
        assertEquals(sourceBefore, FileSupport.readString(source));
        assertEquals(2, incompatible.exitCode);
        assertTrue(incompatible.output.contains("--check 不能与查询、JSON 或导出参数一起使用"));
    }

    private int execute(Path workspace, String... args) {
        return new Main(workspace).execute(args);
    }

    private String verificationCommandConfig() {
        String javaCommand = System.getProperty("java.home") + "/bin/java";
        return "version: 1\n"
                + "verification:\n"
                + "  compile:\n"
                + "    enabled: true\n"
                + "    command:\n"
                + "      - " + javaCommand + "\n"
                + "      - -version\n"
                + "  test:\n"
                + "    enabled: true\n"
                + "    command:\n"
                + "      - " + javaCommand + "\n"
                + "      - --cx-invalid-option\n";
    }

    private String timeoutVerificationCommandConfig() {
        String javaCommand = System.getProperty("java.home") + "/bin/java";
        return "version: 1\n"
                + "verification:\n"
                + "  compile:\n"
                + "    enabled: true\n"
                + "    timeoutSeconds: 1\n"
                + "    command:\n"
                + "      - " + javaCommand + "\n"
                + "      - -cp\n"
                + "      - " + yamlString(testClassPath()) + "\n"
                + "      - com.cx.cli.CommandTestProgram\n"
                + "      - sleep\n"
                + "  test:\n"
                + "    enabled: false\n"
                + "    command: []\n";
    }

    private String verboseVerificationCommandConfig() {
        String javaCommand = System.getProperty("java.home") + "/bin/java";
        return "version: 1\n"
                + "verification:\n"
                + "  compile:\n"
                + "    enabled: false\n"
                + "    command: []\n"
                + "  test:\n"
                + "    enabled: true\n"
                + "    command:\n"
                + "      - " + javaCommand + "\n"
                + "      - -cp\n"
                + "      - " + yamlString(testClassPath()) + "\n"
                + "      - com.cx.cli.CommandTestProgram\n"
                + "      - failure\n";
    }

    private String invalidTimeoutVerificationCommandConfig() {
        String javaCommand = System.getProperty("java.home") + "/bin/java";
        return "version: 1\n"
                + "verification:\n"
                + "  compile:\n"
                + "    enabled: true\n"
                + "    timeoutSeconds: 0\n"
                + "    command:\n"
                + "      - " + javaCommand + "\n"
                + "      - -version\n"
                + "  test:\n"
                + "    enabled: false\n"
                + "    command: []\n";
    }

    private String testClassPath() {
        return System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
    }

    private String yamlString(String value) {
        return "'" + value.replace("'", "''") + "'";
    }

    private CommandResult executeWithOutput(Path workspace, String... args) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ByteArrayOutputStream error = new ByteArrayOutputStream();
        PrintStream oldOut = System.out;
        PrintStream oldErr = System.err;
        try {
            System.setOut(new PrintStream(output, true, "UTF-8"));
            System.setErr(new PrintStream(error, true, "UTF-8"));
            int exitCode = new Main(workspace).execute(args);
            return new CommandResult(exitCode, output.toString("UTF-8") + error.toString("UTF-8"));
        } finally {
            System.setOut(oldOut);
            System.setErr(oldErr);
        }
    }

    private static class CommandResult {
        private final int exitCode;
        private final String output;

        private CommandResult(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output;
        }
    }
}
