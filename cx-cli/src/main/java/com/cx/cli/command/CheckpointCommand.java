package com.cx.cli.command;

import com.cx.core.checkpoint.Checkpoint;
import com.cx.core.checkpoint.CheckpointKind;
import com.cx.core.checkpoint.FileCheckpointRepository;
import com.cx.core.event.TaskEventType;
import com.cx.core.task.Task;
import com.cx.git.GitFileChange;
import com.cx.git.JGitService;
import picocli.CommandLine;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@CommandLine.Command(
        name = "checkpoint",
        description = "创建、查看或对比当前任务 checkpoint"
)
public class CheckpointCommand extends CommandSupport {

    public CheckpointCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        Task task = taskService().current();
        if (task == null) {
            throw new CommandLine.ParameterException(new CommandLine(this), "当前没有任务，无法创建 checkpoint。");
        }
        JGitService gitService = new JGitService(workspace);
        List<GitFileChange> changes = gitService.getChanges();
        String changesText = changesText(changes);
        Checkpoint checkpoint = new FileCheckpointRepository(workspace)
                .create(task, gitService.currentBranch(), gitService.currentCommit(), dirtyState(changes),
                        changesText, gitService.getDiff());
        recordEvent(task, TaskEventType.CHECKPOINT_CREATED, "创建 checkpoint", checkpoint.getId());
        System.out.println("Checkpoint 已创建");
        System.out.println("Checkpoint ID: " + checkpoint.getId());
        System.out.println("任务: " + checkpoint.getTaskId());
        System.out.println("Git: " + checkpoint.getGitBranch() + " " + checkpoint.getGitCommit());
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

    @CommandLine.Command(name = "list", description = "列出当前任务 checkpoint")
    public static class ListCommand extends CommandSupport {
        public ListCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = taskService().current();
            if (task == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), "当前没有任务，无法列出 checkpoint。");
            }
            List<Checkpoint> checkpoints = new FileCheckpointRepository(workspace).list(task.getId());
            if (checkpoints.isEmpty()) {
                System.out.println("当前任务没有 checkpoint。");
                return;
            }
            System.out.println("Checkpoint 列表:");
            for (Checkpoint checkpoint : checkpoints) {
                System.out.println(checkpoint.getId()
                        + checkpointKindLabel(checkpoint)
                        + " " + checkpoint.getGitBranch()
                        + " " + checkpoint.getGitCommit()
                        + " " + checkpoint.getGitDirtyState().replace(System.lineSeparator(), " "));
            }
        }
    }

    @CommandLine.Command(name = "show", description = "查看指定 checkpoint")
    public static class ShowCommand extends CommandSupport {
        @CommandLine.Parameters(index = "0", description = "Checkpoint ID")
        private String checkpointId;

        public ShowCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = taskService().current();
            if (task == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), "当前没有任务，无法查看 checkpoint。");
            }
            FileCheckpointRepository repository = new FileCheckpointRepository(workspace);
            Checkpoint checkpoint = repository.find(task.getId(), checkpointId);
            if (checkpoint == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), "checkpoint 不存在: " + checkpointId);
            }
            System.out.println("Checkpoint: " + checkpoint.getId());
            System.out.println("任务: " + checkpoint.getTaskId());
            System.out.println("Git: " + checkpoint.getGitBranch() + " " + checkpoint.getGitCommit());
            System.out.println("类型: " + checkpointKindDescription(checkpoint));
            System.out.println("工作区状态: " + checkpoint.getGitDirtyState());
            System.out.println();
            System.out.println("## 修改清单");
            System.out.print(repository.readChanges(checkpoint));
            System.out.println();
            System.out.println("## Patch");
            System.out.print(repository.readDiff(checkpoint));
        }
    }

    @CommandLine.Command(name = "diff", description = "对比两个 checkpoint 的修改清单和 patch")
    public static class DiffCommand extends CommandSupport {
        @CommandLine.Parameters(index = "0", description = "第一个 Checkpoint ID")
        private String leftCheckpointId;

        @CommandLine.Parameters(index = "1", description = "第二个 Checkpoint ID")
        private String rightCheckpointId;

        public DiffCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = taskService().current();
            if (task == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), "当前没有任务，无法对比 checkpoint。");
            }
            FileCheckpointRepository repository = new FileCheckpointRepository(workspace);
            Checkpoint left = repository.find(task.getId(), leftCheckpointId);
            Checkpoint right = repository.find(task.getId(), rightCheckpointId);
            if (left == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), "checkpoint 不存在: " + leftCheckpointId);
            }
            if (right == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), "checkpoint 不存在: " + rightCheckpointId);
            }

            Set<String> leftChanges = changes(repository.readChanges(left));
            Set<String> rightChanges = changes(repository.readChanges(right));
            System.out.println("Checkpoint 对比: " + left.getId() + " -> " + right.getId());
            System.out.println("Git:");
            System.out.println("- " + left.getId() + ": " + left.getGitBranch() + " " + left.getGitCommit());
            System.out.println("- " + right.getId() + ": " + right.getGitBranch() + " " + right.getGitCommit());
            printOnlyIn("仅在 " + left.getId(), difference(leftChanges, rightChanges));
            printOnlyIn("仅在 " + right.getId(), difference(rightChanges, leftChanges));
            System.out.println("Patch 内容: " + (repository.readDiff(left).equals(repository.readDiff(right)) ? "相同" : "不同"));
        }

        private Set<String> changes(String changesText) {
            Set<String> changes = new LinkedHashSet<String>();
            String[] lines = changesText.split("\\r?\\n");
            for (String line : lines) {
                if (line.trim().length() > 0 && !"clean".equals(line.trim())) {
                    changes.add(line.trim());
                }
            }
            return changes;
        }

        private Set<String> difference(Set<String> source, Set<String> other) {
            Set<String> result = new LinkedHashSet<String>(source);
            result.removeAll(other);
            return result;
        }

        private void printOnlyIn(String title, Set<String> changes) {
            System.out.println("## " + title);
            if (changes.isEmpty()) {
                System.out.println("- 无");
                return;
            }
            for (String change : changes) {
                System.out.println("- " + change);
            }
        }
    }

    private static String checkpointKindLabel(Checkpoint checkpoint) {
        return checkpoint.getKind() == CheckpointKind.PRE_RESTORE ? " [恢复前]" : "";
    }

    private static String checkpointKindDescription(Checkpoint checkpoint) {
        if (checkpoint.getKind() != CheckpointKind.PRE_RESTORE) {
            return "普通";
        }
        return "恢复前（目标 checkpoint: " + checkpoint.getRelatedCheckpointId() + "）";
    }
}
