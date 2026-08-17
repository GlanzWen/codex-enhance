package com.cx.cli.command;

import com.cx.core.task.Task;
import picocli.CommandLine;

import java.nio.file.Path;

@CommandLine.Command(name = "task", description = "创建任务")
public class TaskCommand extends CommandSupport {
    @CommandLine.Parameters(index = "0", description = "任务标题")
    private String title;

    public TaskCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        Task task = taskService().create(title, title);
        System.out.println("任务已创建");
        System.out.println("任务 ID: " + task.getId());
        System.out.println("目标: " + task.getGoal());
        System.out.println("状态: " + task.getStatus());
    }
}
