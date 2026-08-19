package com.cx.cli.command;

import com.cx.core.checkpoint.Checkpoint;
import com.cx.core.checkpoint.FileCheckpointRepository;
import com.cx.core.restore.FileRestoreTransactionRepository;
import com.cx.core.restore.RestoreTransaction;
import com.cx.core.event.TaskEventType;
import com.cx.core.task.Task;
import com.cx.git.GitFileChange;
import com.cx.git.JGitService;
import org.eclipse.jgit.api.ApplyResult;
import org.eclipse.jgit.api.Git;
import picocli.CommandLine;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@CommandLine.Command(name = "restore", description = "预检或应用 checkpoint patch")
public class RestoreCommand extends CommandSupport {
    @CommandLine.Option(names = "--checkpoint", description = "Checkpoint ID")
    private String checkpointId;

    @CommandLine.Option(names = "--apply", description = "实际应用 patch；不指定时只做 dry-run 预检")
    private boolean apply;

    public RestoreCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        Task task = taskService().current();
        if (task == null) {
            throw new CommandLine.ParameterException(new CommandLine(this), "当前没有任务，无法 restore。");
        }
        if (checkpointId == null || checkpointId.trim().length() == 0) {
            throw new CommandLine.ParameterException(new CommandLine(this), "缺少必填参数: --checkpoint");
        }
        FileCheckpointRepository checkpointRepository = new FileCheckpointRepository(workspace);
        Checkpoint checkpoint = checkpointRepository.find(task.getId(), checkpointId);
        if (checkpoint == null) {
            throw new CommandLine.ParameterException(new CommandLine(this), "checkpoint 不存在: " + checkpointId);
        }
        String patch = checkpointRepository.readDiff(checkpoint);
        if (patch.trim().length() == 0 || patch.startsWith("# Git diff patch unavailable")) {
            throw new CommandLine.ParameterException(new CommandLine(this), "checkpoint patch 不可应用: " + checkpointId);
        }
        if (apply) {
            applyWithProtection(task, checkpoint, patch, checkpointRepository);
        } else {
            dryRun(checkpoint, patch);
        }
    }

    private void dryRun(Checkpoint checkpoint, String patch) {
        Path sandbox = createSandbox();
        try {
            ApplyResult result = applyPatch(sandbox, patch, "预检");
            System.out.println("Patch 预检通过: " + checkpoint.getId());
            printUpdatedFiles(sandbox, result);
            System.out.println("未修改当前工作区。使用 --apply 实际应用。");
        } finally {
            deleteQuietly(sandbox);
        }
    }

    private void applyWithProtection(Task task,
                                     Checkpoint checkpoint,
                                     String patch,
                                     FileCheckpointRepository checkpointRepository) {
        ApplyResult preview = previewForApply(patch);
        Checkpoint preRestore = createPreRestoreCheckpoint(task, checkpoint.getId(), checkpointRepository);
        FileRestoreTransactionRepository transactionRepository = new FileRestoreTransactionRepository(workspace);
        RestoreTransaction transaction = transactionRepository.start(task.getId(), checkpoint.getId(),
                preRestore.getId(), updatedPaths(workspace, preview));

        ApplyResult result = applyPatch(workspace, patch, "应用");
        transactionRepository.markApplied(transaction);
        recordEvent(task, TaskEventType.RESTORE_APPLIED, "应用 checkpoint patch", transaction.getId());
        System.out.println("恢复前 Checkpoint 已创建: " + preRestore.getId());
        System.out.println("Patch 已应用: " + checkpoint.getId());
        printUpdatedFiles(workspace, result);
        System.out.println("可使用 restore rollback 回滚本次恢复。");
    }

    private ApplyResult previewForApply(String patch) {
        Path sandbox = createSandbox();
        try {
            return applyPatch(sandbox, patch, "预检");
        } finally {
            deleteQuietly(sandbox);
        }
    }

    private Checkpoint createPreRestoreCheckpoint(Task task,
                                                   String targetCheckpointId,
                                                   FileCheckpointRepository repository) {
        JGitService gitService = new JGitService(workspace);
        List<GitFileChange> changes = gitService.getChanges();
        return repository.createPreRestore(task, gitService.currentBranch(), gitService.currentCommit(),
                dirtyState(changes), changesText(changes), gitService.getDiff(), targetCheckpointId);
    }

    private String dirtyState(List<GitFileChange> changes) {
        if (changes.isEmpty()) {
            return "clean";
        }
        StringBuilder builder = new StringBuilder("dirty:");
        for (GitFileChange change : changes) {
            builder.append(System.lineSeparator()).append("- ").append(change.getType()).append(" ").append(change.getPath());
        }
        return builder.toString();
    }

    private String changesText(List<GitFileChange> changes) {
        if (changes.isEmpty()) {
            return "clean" + System.lineSeparator();
        }
        StringBuilder builder = new StringBuilder();
        for (GitFileChange change : changes) {
            builder.append(change.getType()).append(" ").append(change.getPath()).append(System.lineSeparator());
        }
        return builder.toString();
    }

    private ApplyResult applyPatch(Path targetWorkspace, String patch, String stage) {
        Git git = openGit(targetWorkspace);
        try {
            return git.apply()
                    .setPatch(new ByteArrayInputStream(patch.getBytes(StandardCharsets.UTF_8)))
                    .call();
        } catch (Exception e) {
            throw patchFailure(stage, patch, e);
        } finally {
            git.close();
        }
    }

    private CommandLine.ParameterException patchFailure(String stage, String patch, Exception cause) {
        StringBuilder message = new StringBuilder();
        message.append("Patch ").append(stage).append("失败: ").append(checkpointId);
        message.append(System.lineSeparator()).append("可能冲突文件:");
        List<String> paths = candidatePaths(patch);
        if (paths.isEmpty()) {
            message.append(System.lineSeparator()).append("- 无法从 patch 识别文件");
        } else {
            for (String path : paths) {
                message.append(System.lineSeparator()).append("- ").append(path);
            }
        }
        message.append(System.lineSeparator()).append("原因: ").append(rootCauseMessage(cause));
        return new CommandLine.ParameterException(new CommandLine(this), message.toString());
    }

    private String rootCauseMessage(Throwable cause) {
        Throwable current = cause;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? "JGit 未返回具体原因" : current.getMessage();
    }

    private List<String> candidatePaths(String patch) {
        Set<String> paths = new LinkedHashSet<String>();
        String[] lines = patch.split("\\r?\\n");
        for (String line : lines) {
            if (line.startsWith("+++ b/")) {
                paths.add(line.substring("+++ b/".length()));
            } else if (line.startsWith("--- a/")) {
                paths.add(line.substring("--- a/".length()));
            }
        }
        return new ArrayList<String>(paths);
    }

    private Git openGit(Path targetWorkspace) {
        try {
            return Git.open(targetWorkspace.toFile());
        } catch (IOException e) {
            throw new IllegalStateException("打开 Git 仓库失败: " + targetWorkspace, e);
        }
    }

    private Path createSandbox() {
        try {
            Path sandbox = Files.createTempDirectory("cx-restore-dry-run");
            copyDirectory(workspace, sandbox);
            return sandbox;
        } catch (IOException e) {
            throw new IllegalStateException("创建 restore dry-run 沙箱失败", e);
        }
    }

    private void copyDirectory(final Path source, final Path target) throws IOException {
        Files.walkFileTree(source, new SimpleFileVisitor<Path>() {
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Files.createDirectories(target.resolve(source.relativize(dir)));
                return FileVisitResult.CONTINUE;
            }

            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.copy(file, target.resolve(source.relativize(file)), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private void deleteQuietly(Path directory) {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try {
            Files.walkFileTree(directory, new SimpleFileVisitor<Path>() {
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    Files.delete(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ignored) {
        }
    }

    private List<String> updatedPaths(Path base, ApplyResult result) {
        List<String> paths = new ArrayList<String>();
        for (java.io.File file : result.getUpdatedFiles()) {
            paths.add(displayPath(base, file));
        }
        return paths;
    }

    private void printUpdatedFiles(Path base, ApplyResult result) {
        for (String path : updatedPaths(base, result)) {
            System.out.println("- " + path);
        }
    }

    private String displayPath(Path base, java.io.File file) {
        Path filePath = file.toPath();
        if (!filePath.isAbsolute()) {
            return filePath.normalize().toString();
        }
        Path basePath = base.toAbsolutePath().normalize();
        Path normalized = filePath.toAbsolutePath().normalize();
        return normalized.startsWith(basePath) ? basePath.relativize(normalized).toString() : file.getName();
    }

    @CommandLine.Command(name = "rollback", description = "回滚最新一笔未回滚的 restore")
    public static class RollbackCommand extends CommandSupport {
        @CommandLine.Option(names = "--restore", description = "指定恢复事务 ID")
        private String restoreId;

        public RollbackCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = taskService().current();
            if (task == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), "当前没有任务，无法回滚 restore。");
            }
            FileRestoreTransactionRepository repository = new FileRestoreTransactionRepository(workspace);
            RestoreTransaction transaction = restoreId == null
                    ? repository.latestRollbackable(task.getId())
                    : repository.find(task.getId(), restoreId);
            if (transaction == null) {
                if (restoreId == null) {
                    throw new CommandLine.ParameterException(new CommandLine(this), "当前任务没有可回滚的 restore。");
                }
                throw new CommandLine.ParameterException(new CommandLine(this), "恢复事务不存在: " + restoreId);
            }
            if (transaction.isRolledBack()) {
                throw new CommandLine.ParameterException(new CommandLine(this), "恢复事务已回滚: " + restoreId + "，不能重复回滚。");
            }
            List<String> changed = repository.changedSinceRestore(transaction);
            if (!changed.isEmpty()) {
                StringBuilder message = new StringBuilder("回滚已拒绝，以下文件在恢复后发生变化:");
                for (String path : changed) {
                    message.append(System.lineSeparator()).append("- ").append(path);
                }
                throw new CommandLine.ParameterException(new CommandLine(this), message.toString());
            }
            repository.rollback(transaction);
            recordEvent(task, TaskEventType.RESTORE_ROLLED_BACK, "回滚 restore", transaction.getId());
            System.out.println("恢复已回滚: " + transaction.getId());
            System.out.println("恢复前 Checkpoint: " + transaction.getPreRestoreCheckpointId());
        }
    }

    @CommandLine.Command(name = "list", description = "列出当前任务恢复事务")
    public static class ListCommand extends CommandSupport {
        public ListCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = requireTask("当前没有任务，无法列出恢复事务。");
            FileRestoreTransactionRepository repository = new FileRestoreTransactionRepository(workspace);
            List<RestoreTransaction> transactions = repository.listTransactions(task.getId());
            if (transactions.isEmpty()) {
                System.out.println("当前任务没有恢复事务。");
                return;
            }
            System.out.println("恢复事务列表:");
            for (RestoreTransaction transaction : transactions) {
                System.out.println(transaction.getId()
                        + " " + status(transaction)
                        + " 来源=" + transaction.getSourceCheckpointId()
                        + " 恢复前=" + transaction.getPreRestoreCheckpointId()
                        + " 时间=" + transaction.getTimestamp()
                        + " 文件数=" + transaction.getFiles().size());
            }
        }

        private Task requireTask(String message) {
            Task task = taskService().current();
            if (task == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), message);
            }
            return task;
        }
    }

    @CommandLine.Command(name = "show", description = "查看指定恢复事务")
    public static class ShowCommand extends CommandSupport {
        @CommandLine.Parameters(index = "0", description = "恢复事务 ID")
        private String restoreId;

        public ShowCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = taskService().current();
            if (task == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), "当前没有任务，无法查看恢复事务。");
            }
            FileRestoreTransactionRepository repository = new FileRestoreTransactionRepository(workspace);
            RestoreTransaction transaction = repository.find(task.getId(), restoreId);
            if (transaction == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), "恢复事务不存在: " + restoreId);
            }
            System.out.println("恢复事务: " + transaction.getId());
            System.out.println("状态: " + status(transaction));
            System.out.println("来源 checkpoint: " + transaction.getSourceCheckpointId());
            System.out.println("恢复前 checkpoint: " + transaction.getPreRestoreCheckpointId());
            System.out.println("时间: " + transaction.getTimestamp());
            System.out.println("受影响文件:");
            for (com.cx.core.restore.RestoreFileSnapshot file : transaction.getFiles()) {
                System.out.println("- " + file.getPath()
                        + " 存在于恢复前=" + file.isExisted()
                        + " 恢复后 SHA-256: " + file.getRestoredSha256());
            }
        }
    }

    private static String status(RestoreTransaction transaction) {
        if (transaction.isRolledBack()) {
            return "ROLLED_BACK";
        }
        if (transaction.isApplied()) {
            return "APPLIED";
        }
        return "PREPARED";
    }
}
