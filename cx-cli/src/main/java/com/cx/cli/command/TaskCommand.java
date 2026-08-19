package com.cx.cli.command;

import com.cx.core.task.Task;
import com.cx.core.event.TaskEventType;
import com.cx.core.task.TaskStatus;
import com.cx.core.task.TaskStatusTransitionPolicy;
import picocli.CommandLine;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@CommandLine.Command(name = "task", description = "创建或更新任务")
public class TaskCommand extends CommandSupport {
    @CommandLine.Option(names = "--include", description = "允许修改的路径规则")
    private List<String> includes = new ArrayList<String>();

    @CommandLine.Option(names = "--exclude", description = "禁止修改的路径规则")
    private List<String> excludes = new ArrayList<String>();

    @CommandLine.Parameters(index = "0", arity = "0..1", description = "任务标题")
    private String title;

    public TaskCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        if (title == null || title.trim().length() == 0) {
            throw new CommandLine.ParameterException(new CommandLine(this), "任务标题不能为空");
        }
        String normalizedTitle = title.trim();
        Task task = taskService().create(normalizedTitle, normalizedTitle);
        task.setScopeIncludes(includes);
        task.setScopeExcludes(excludes);
        taskService().save(task);
        recordEvent(task, TaskEventType.TASK_CREATED, "创建任务", task.getId());
        System.out.println("任务已创建");
        System.out.println("任务 ID: " + task.getId());
        System.out.println("目标: " + task.getGoal());
        System.out.println("状态: " + task.getStatus());
        if (!includes.isEmpty()) {
            System.out.println("允许范围: " + String.join(", ", includes));
        }
        if (!excludes.isEmpty()) {
            System.out.println("排除范围: " + String.join(", ", excludes));
        }
    }

    @CommandLine.Command(name = "update", mixinStandardHelpOptions = true, description = "更新当前任务状态")
    public static class UpdateCommand extends CommandSupport {
        private final TaskStatusTransitionPolicy statusTransitionPolicy = new TaskStatusTransitionPolicy();

        @CommandLine.Option(names = "--status", description = "任务状态")
        private String statusName;

        @CommandLine.Option(names = "--current-step", description = "当前步骤")
        private String currentStep;

        @CommandLine.Option(names = "--next-action", description = "下一步动作")
        private String nextAction;

        public UpdateCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = taskService().current();
            if (task == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), "当前没有任务，无法更新任务。");
            }
            if (statusName == null && currentStep == null && nextAction == null) {
                throw new CommandLine.ParameterException(new CommandLine(this), "至少提供一个更新参数");
            }

            TaskStatus status = parseStatus(statusName);
            String normalizedCurrentStep = normalizeText(currentStep, "当前步骤不能为空");
            String normalizedNextAction = normalizeText(nextAction, "下一步动作不能为空");
            validateStatusTransition(task.getStatus(), status);
            List<String> updatedFields = new ArrayList<String>();
            if (status != null) {
                task.setStatus(status);
                updatedFields.add("状态 " + status.name());
            }
            if (normalizedCurrentStep != null) {
                task.setCurrentStep(normalizedCurrentStep);
                updatedFields.add("当前步骤");
            }
            if (normalizedNextAction != null) {
                task.setNextAction(normalizedNextAction);
                updatedFields.add("下一步动作");
            }
            taskService().save(task);
            recordEvent(task, TaskEventType.TASK_UPDATED, "更新任务: " + String.join("、", updatedFields), task.getId());
            System.out.println("任务已更新");
            System.out.println("任务 ID: " + task.getId());
            System.out.println("状态: " + task.getStatus());
            System.out.println("当前步骤: " + nullToEmpty(task.getCurrentStep()));
            System.out.println("下一步动作: " + nullToEmpty(task.getNextAction()));
        }

        private TaskStatus parseStatus(String value) {
            if (value == null) {
                return null;
            }
            String normalized = value.trim();
            if (normalized.length() == 0) {
                throw new CommandLine.ParameterException(new CommandLine(this), "任务状态不能为空");
            }
            try {
                return TaskStatus.valueOf(normalized.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new CommandLine.ParameterException(new CommandLine(this), "不支持的任务状态: " + value);
            }
        }

        private void validateStatusTransition(TaskStatus current, TaskStatus target) {
            if (target == null) {
                return;
            }
            try {
                statusTransitionPolicy.validate(current, target);
            } catch (IllegalArgumentException e) {
                throw new CommandLine.ParameterException(new CommandLine(this), e.getMessage());
            }
        }

        private String normalizeText(String value, String emptyMessage) {
            if (value == null) {
                return null;
            }
            String normalized = value.trim();
            if (normalized.length() == 0) {
                throw new CommandLine.ParameterException(new CommandLine(this), emptyMessage);
            }
            return normalized;
        }

        private String nullToEmpty(String value) {
            return value == null ? "" : value;
        }
    }
}
