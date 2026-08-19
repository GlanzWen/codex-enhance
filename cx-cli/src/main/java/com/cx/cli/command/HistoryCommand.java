package com.cx.cli.command;

import com.cx.common.CxPaths;
import com.cx.common.FileSupport;
import com.cx.core.event.FileTaskEventRepository;
import com.cx.core.event.TaskEvent;
import com.cx.core.event.TaskEventLogCheckResult;
import com.cx.core.event.TaskEventType;
import com.cx.core.task.Task;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import picocli.CommandLine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@CommandLine.Command(name = "history", mixinStandardHelpOptions = true, description = "查看当前任务事件历史")
public class HistoryCommand extends CommandSupport {
    @CommandLine.Spec
    private CommandLine.Model.CommandSpec commandSpec;

    @CommandLine.Option(names = "--limit", defaultValue = "50", description = "最多显示的事件数量")
    private Integer limit;

    @CommandLine.Option(names = "--type", description = "按事件类型过滤，可重复传入")
    private List<String> typeNames = new ArrayList<String>();

    @CommandLine.Option(names = "--reference", description = "按引用 ID 精确过滤")
    private String referenceId;

    @CommandLine.Option(names = "--since", description = "按起始时间戳过滤，单位为 epoch 毫秒")
    private Long since;

    @CommandLine.Option(names = "--until", description = "按结束时间戳过滤，单位为 epoch 毫秒")
    private Long until;

    @CommandLine.Option(names = "--json", description = "以 JSON 数组输出")
    private boolean json;

    @CommandLine.Option(names = "--output", description = "将 JSON 数组写入文件，必须与 --json 一起使用")
    private Path output;

    @CommandLine.Option(names = "--check", description = "校验当前任务事件日志完整性")
    private boolean check;

    public HistoryCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        Task task = taskService().current();
        if (task == null) {
            throw new CommandLine.ParameterException(new CommandLine(this), "当前没有任务，无法查看事件历史。");
        }
        if (check) {
            validateCheckOptions();
            check(task);
            return;
        }
        validateOptions();
        validateOutput(task);
        if (limit == null || limit < 1 || limit > 1000) {
            throw new CommandLine.ParameterException(new CommandLine(this), "事件数量限制必须在 1 到 1000 之间");
        }
        List<TaskEvent> events = new FileTaskEventRepository(workspace).query(
                task.getId(), parseTypes(), referenceId, since, until);
        if (events.isEmpty()) {
            if (json) {
                printJson(new ArrayList<TaskEvent>());
                return;
            }
            System.out.println("当前任务没有事件历史。");
            return;
        }
        int start = Math.max(0, events.size() - limit);
        if (json) {
            printJson(events.subList(start, events.size()));
            return;
        }
        System.out.println("任务事件历史:");
        for (int index = start; index < events.size(); index++) {
            TaskEvent event = events.get(index);
            System.out.println(event.getId() + " [" + event.getType() + "] 时间=" + event.getTimestamp());
            if (event.getSummary() != null && event.getSummary().trim().length() > 0) {
                System.out.println("摘要: " + event.getSummary());
            }
            if (event.getReferenceId() != null && event.getReferenceId().trim().length() > 0) {
                System.out.println("引用: " + event.getReferenceId());
            }
        }
    }

    private Set<TaskEventType> parseTypes() {
        Set<TaskEventType> types = new LinkedHashSet<TaskEventType>();
        for (String typeName : typeNames) {
            String normalized = typeName == null ? "" : typeName.trim();
            try {
                types.add(TaskEventType.valueOf(normalized.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw new CommandLine.ParameterException(new CommandLine(this),
                        "不支持的事件类型: " + typeName);
            }
        }
        return types;
    }

    private void validateCheckOptions() {
        if (isMatched("--type") || isMatched("--reference") || isMatched("--since") || isMatched("--until")
                || isMatched("--json") || isMatched("--output") || isMatched("--limit")) {
            throw new CommandLine.ParameterException(new CommandLine(this),
                    "--check 不能与查询、JSON 或导出参数一起使用");
        }
    }

    private boolean isMatched(String optionName) {
        return commandSpec != null && commandSpec.commandLine().getParseResult() != null
                && commandSpec.commandLine().getParseResult().hasMatchedOption(optionName);
    }

    private void check(Task task) {
        TaskEventLogCheckResult result = new FileTaskEventRepository(workspace).check(task.getId());
        if (result.isPassed()) {
            System.out.println("事件历史校验通过");
            System.out.println("任务: " + task.getId());
            System.out.println("有效事件: " + result.getEventCount());
            return;
        }
        System.out.println("事件历史校验失败");
        System.out.println("第 " + result.getLineNumber() + " 行: " + result.getMessage());
        throw new CommandLine.ParameterException(new CommandLine(this), "事件历史校验失败");
    }

    private void validateOptions() {
        if (referenceId != null && referenceId.trim().length() == 0) {
            throw new CommandLine.ParameterException(new CommandLine(this), "引用 ID 不能为空");
        }
        if (since != null && since < 0 || until != null && until < 0) {
            throw new CommandLine.ParameterException(new CommandLine(this), "时间戳不能为负数");
        }
        if (since != null && until != null && since > until) {
            throw new CommandLine.ParameterException(new CommandLine(this), "since 不能大于 until");
        }
    }

    private void validateOutput(Task task) {
        if (output != null && !json) {
            throw new CommandLine.ParameterException(new CommandLine(this),
                    "--output 必须与 --json 一起使用");
        }
        if (output == null) {
            return;
        }
        Path outputFile = output.isAbsolute() ? output : workspace.resolve(output);
        Path sourceFile = CxPaths.eventsFile(workspace, task.getId());
        if (isSourceFile(outputFile, sourceFile)) {
            throw new CommandLine.ParameterException(new CommandLine(this), "不能覆盖事件源文件: " + sourceFile);
        }
    }

    private boolean isSourceFile(Path outputFile, Path sourceFile) {
        Path normalizedOutput = outputFile.toAbsolutePath().normalize();
        Path normalizedSource = sourceFile.toAbsolutePath().normalize();
        if (normalizedOutput.equals(normalizedSource)) {
            return true;
        }
        try {
            return Files.exists(outputFile) && Files.isSameFile(outputFile, sourceFile);
        } catch (IOException e) {
            throw new CommandLine.ParameterException(new CommandLine(this),
                    "无法校验导出文件: " + outputFile);
        }
    }

    private void printJson(List<TaskEvent> events) {
        try {
            String content = new ObjectMapper().writeValueAsString(events);
            System.out.println(content);
            if (output != null) {
                Path outputFile = output.isAbsolute() ? output : workspace.resolve(output);
                FileSupport.writeString(outputFile, content + System.lineSeparator());
            }
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("事件历史 JSON 输出失败", e);
        }
    }
}
