package com.cx.cli.command;

import com.cx.core.checkpoint.Checkpoint;
import com.cx.core.checkpoint.FileCheckpointRepository;
import com.cx.core.context.ContextBuildResult;
import com.cx.core.context.ContextBuilder;
import com.cx.core.context.FileContextRepository;
import com.cx.core.decision.FileDecisionRepository;
import com.cx.core.event.TaskEventType;
import com.cx.core.resume.ResumePromptBuilder;
import com.cx.core.resume.ResumeState;
import com.cx.core.task.Task;
import com.cx.git.GitFileChange;
import com.cx.git.JGitService;
import picocli.CommandLine;

import java.nio.file.Path;
import java.util.List;

@CommandLine.Command(name = "resume", description = "根据最新 checkpoint 输出恢复 Prompt")
public class ResumeCommand extends CommandSupport {
    @CommandLine.Option(names = "--checkpoint", description = "指定 checkpoint ID，默认使用最新 checkpoint")
    private String checkpointId;

    public ResumeCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        Task task = taskService().current();
        if (task == null) {
            throw new CommandLine.ParameterException(new CommandLine(this), "当前没有任务，无法 resume。");
        }
        FileCheckpointRepository checkpointRepository = new FileCheckpointRepository(workspace);
        Checkpoint checkpoint = checkpointId == null
                ? checkpointRepository.latest(task.getId())
                : checkpointRepository.find(task.getId(), checkpointId);
        if (checkpoint == null) {
            String message = checkpointId == null ? "当前任务没有 checkpoint。" : "checkpoint 不存在: " + checkpointId;
            throw new CommandLine.ParameterException(new CommandLine(this), message);
        }
        JGitService gitService = new JGitService(workspace);
        ResumeState state = ResumeState.compare(
                checkpoint,
                gitService.currentBranch(),
                gitService.currentCommit(),
                dirtyState(gitService.getChanges()));
        ContextBuildResult contextBuildResult = new ContextBuilder().build(
                new FileContextRepository(workspace).list(task.getId()),
                new FileDecisionRepository(workspace).list(task.getId()),
                ContextBuilder.DEFAULT_MAX_CHARS);
        String prompt = new ResumePromptBuilder().build(task, checkpoint, state, contextBuildResult);
        recordEvent(task, TaskEventType.RESUME_GENERATED, "生成恢复 Prompt", checkpoint.getId());
        System.out.print(prompt);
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
}
