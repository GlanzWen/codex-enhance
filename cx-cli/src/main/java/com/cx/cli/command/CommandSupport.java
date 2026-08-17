package com.cx.cli.command;

import com.cx.core.task.FileTaskRepository;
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
}
