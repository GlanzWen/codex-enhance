package com.cx.cli.command;

import com.cx.core.task.Task;
import picocli.CommandLine;

import java.nio.file.Path;

@CommandLine.Command(name = "status", description = "查看当前任务")
public class StatusCommand extends CommandSupport {

    public StatusCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        Task task = taskService().current();
        if (task == null) {
            System.out.println("当前没有任务。");
            return;
        }
        System.out.println("任务 ID: " + task.getId());
        System.out.println("标题: " + task.getTitle());
        System.out.println("状态: " + task.getStatus());
        System.out.println("当前步骤: " + nullToEmpty(task.getCurrentStep()));
        System.out.println("下一步动作: " + nullToEmpty(task.getNextAction()));
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
