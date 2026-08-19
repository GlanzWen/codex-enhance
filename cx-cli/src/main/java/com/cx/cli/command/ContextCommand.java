package com.cx.cli.command;

import com.cx.core.context.ContextBuildResult;
import com.cx.core.context.ContextBuilder;
import com.cx.core.context.ContextItem;
import com.cx.core.context.ContextType;
import com.cx.core.context.FileContextRepository;
import com.cx.core.event.TaskEventType;
import com.cx.core.decision.FileDecisionRepository;
import com.cx.core.task.Task;
import picocli.CommandLine;

import java.nio.file.Path;
import java.util.List;

@CommandLine.Command(name = "context", description = "维护或构建当前任务的补充上下文")
public class ContextCommand extends CommandSupport {

    public ContextCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        throw new CommandLine.ParameterException(new CommandLine(this), "请使用 context add、list 或 build。\n");
    }

    @CommandLine.Command(name = "add", description = "添加当前任务的补充上下文")
    public static class AddCommand extends CommandSupport {
        @CommandLine.Option(names = "--type", required = true, description = "上下文类型")
        private String typeText;

        @CommandLine.Option(names = "--priority", required = true, description = "优先级，0 最重要，9 最低")
        private Integer priority;

        @CommandLine.Option(names = "--source", defaultValue = "manual", description = "上下文来源")
        private String source;

        @CommandLine.Parameters(index = "0", description = "上下文内容")
        private String content;

        public AddCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = requireTask(this, "添加上下文");
            ContextType type = parseType();
            validatePriority(priority);
            String normalizedSource = requireText(source, "上下文来源不能为空");
            String normalizedContent = requireText(content, "上下文内容不能为空");
            ContextItem item = new FileContextRepository(workspace).create(task, type, priority,
                    normalizedSource, normalizedContent);
            recordEvent(task, TaskEventType.CONTEXT_ADDED,
                    "添加 " + type + " 上下文，优先级 " + priority, item.getId());
            System.out.println("上下文已添加");
            System.out.println("Context ID: " + item.getId());
            System.out.println("类型: " + item.getType());
            System.out.println("优先级: " + item.getPriority());
        }

        private ContextType parseType() {
            try {
                return ContextType.parse(typeText);
            } catch (IllegalArgumentException e) {
                throw new CommandLine.ParameterException(new CommandLine(this), e.getMessage());
            }
        }
    }

    @CommandLine.Command(name = "list", description = "列出当前任务的补充上下文")
    public static class ListCommand extends CommandSupport {
        public ListCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = requireTask(this, "查看上下文");
            List<ContextItem> items = new FileContextRepository(workspace).list(task.getId());
            if (items.isEmpty()) {
                System.out.println("当前任务没有补充上下文。");
                return;
            }
            System.out.println("任务补充上下文:");
            for (ContextItem item : items) {
                System.out.println(item.getId() + " [P" + item.getPriority() + "][" + item.getType()
                        + "][" + item.getSource() + "]");
                System.out.println(item.getContent());
            }
        }
    }

    @CommandLine.Command(name = "build", description = "按预算构建当前任务上下文")
    public static class BuildCommand extends CommandSupport {
        @CommandLine.Option(names = "--max-chars", defaultValue = "12000", description = "可选内容字符预算")
        private Integer maxChars;

        public BuildCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = requireTask(this, "构建上下文");
            validateMaxChars(maxChars);
            ContextBuildResult result = new ContextBuilder().build(
                    new FileContextRepository(workspace).list(task.getId()),
                    new FileDecisionRepository(workspace).list(task.getId()), maxChars);
            recordEvent(task, TaskEventType.CONTEXT_BUILT,
                    "构建任务上下文，字符预算 " + maxChars, null);
            printTaskSummary(task);
            System.out.print(result.toPromptSections());
        }
    }

    private static Task requireTask(CommandSupport command, String action) {
        Task task = command.taskService().current();
        if (task == null) {
            throw new CommandLine.ParameterException(new CommandLine(command), "当前没有任务，无法" + action + "。");
        }
        return task;
    }

    private static void validatePriority(Integer priority) {
        if (priority == null || priority < 0 || priority > 9) {
            throw new CommandLine.ParameterException(new CommandLine(new ContextCommand(null)),
                    "上下文优先级必须在 0 到 9 之间");
        }
    }

    private static void validateMaxChars(Integer maxChars) {
        if (maxChars == null || maxChars < 1 || maxChars > 100000) {
            throw new CommandLine.ParameterException(new CommandLine(new ContextCommand(null)),
                    "上下文字符预算必须在 1 到 100000 之间");
        }
    }

    private static String requireText(String value, String message) {
        if (value == null || value.trim().length() == 0) {
            throw new CommandLine.ParameterException(new CommandLine(new ContextCommand(null)), message);
        }
        return value.trim();
    }

    private static void printTaskSummary(Task task) {
        System.out.println("# CX 任务 Context");
        System.out.println();
        System.out.println("## 任务");
        System.out.println("任务 ID: " + task.getId());
        System.out.println("标题: " + empty(task.getTitle()));
        System.out.println("目标: " + empty(task.getGoal()));
        System.out.println("状态: " + task.getStatus());
        System.out.println("当前步骤: " + empty(task.getCurrentStep()));
        System.out.println("下一步动作: " + empty(task.getNextAction()));
        System.out.println();
    }

    private static String empty(String value) {
        return value == null ? "" : value;
    }
}
