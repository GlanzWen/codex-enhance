package com.cx.cli.command;

import com.cx.core.decision.Decision;
import com.cx.core.decision.FileDecisionRepository;
import com.cx.core.event.TaskEventType;
import com.cx.core.task.Task;
import picocli.CommandLine;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@CommandLine.Command(name = "decision", description = "维护当前任务的已确认决策")
public class DecisionCommand extends CommandSupport {

    public DecisionCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        throw new CommandLine.ParameterException(new CommandLine(this), "请使用 decision add 或 list。\n");
    }

    @CommandLine.Command(name = "add", description = "添加当前任务的已确认决策")
    public static class AddCommand extends CommandSupport {
        @CommandLine.Option(names = "--topic", required = true, description = "决策主题")
        private String topic;

        @CommandLine.Option(names = "--reason", description = "决策原因，可重复传入")
        private List<String> reasons = new ArrayList<String>();

        @CommandLine.Option(names = "--alternative", description = "备选方案，可重复传入")
        private List<String> alternatives = new ArrayList<String>();

        @CommandLine.Parameters(index = "0", description = "已确认的决策")
        private String decisionText;

        public AddCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = requireTask(this, "添加决策");
            Decision decision = new FileDecisionRepository(workspace).create(task,
                    requireText(topic, "决策主题不能为空"), requireText(decisionText, "决策内容不能为空"),
                    normalizedValues(reasons), normalizedValues(alternatives));
            recordEvent(task, TaskEventType.DECISION_ADDED, "添加已确认决策", decision.getId());
            System.out.println("决策已添加");
            System.out.println("Decision ID: " + decision.getId());
            System.out.println("主题: " + decision.getTopic());
        }
    }

    @CommandLine.Command(name = "list", description = "列出当前任务的已确认决策")
    public static class ListCommand extends CommandSupport {
        public ListCommand(Path workspace) {
            super(workspace);
        }

        public void run() {
            Task task = requireTask(this, "查看决策");
            List<Decision> decisions = new FileDecisionRepository(workspace).list(task.getId());
            if (decisions.isEmpty()) {
                System.out.println("当前任务没有已确认决策。");
                return;
            }
            for (Decision decision : decisions) {
                System.out.println(decision.getId() + " [" + decision.getStatus() + "] " + decision.getTopic());
                System.out.println("决定: " + decision.getDecision());
                printValues("原因:", decision.getReasons());
                printValues("备选方案:", decision.getAlternatives());
            }
        }
    }

    private static Task requireTask(CommandSupport command, String action) {
        Task task = command.taskService().current();
        if (task == null) {
            throw new CommandLine.ParameterException(new CommandLine(command), "当前没有任务，无法" + action + "。");
        }
        return task;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.trim().length() == 0) {
            throw new CommandLine.ParameterException(new CommandLine(new DecisionCommand(null)), message);
        }
        return value.trim();
    }

    private static List<String> normalizedValues(List<String> values) {
        if (values == null || values.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> normalized = new ArrayList<String>();
        for (String value : values) {
            if (value != null && value.trim().length() > 0) {
                normalized.add(value.trim());
            }
        }
        return normalized;
    }

    private static void printValues(String title, List<String> values) {
        if (values.isEmpty()) {
            return;
        }
        System.out.println(title);
        for (String value : values) {
            System.out.println("- " + value);
        }
    }
}
