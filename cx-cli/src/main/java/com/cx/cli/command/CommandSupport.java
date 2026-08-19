package com.cx.cli.command;

import com.cx.core.task.FileTaskRepository;
import com.cx.core.event.FileTaskEventRepository;
import com.cx.core.event.TaskEventType;
import com.cx.core.task.Task;
import com.cx.core.task.TaskService;

import java.nio.file.Path;

abstract class CommandSupport implements Runnable {
    protected final Path workspace;

    protected CommandSupport(Path workspace) {
        this.workspace = workspace;
    }

    protected TaskService taskService() {
        return new TaskService(new FileTaskRepository(workspace));
    }

    protected void recordEvent(Task task, TaskEventType type, String summary, String referenceId) {
        new FileTaskEventRepository(workspace).append(task, type, summary, referenceId);
    }
}
