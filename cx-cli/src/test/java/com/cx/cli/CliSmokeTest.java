package com.cx.cli;

import org.eclipse.jgit.api.Git;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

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

    private int execute(Path workspace, String... args) {
        return new Main(workspace).execute(args);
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
