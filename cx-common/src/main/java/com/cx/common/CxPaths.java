package com.cx.common;

import java.nio.file.Path;

public final class CxPaths {
    public static final String CX_DIR = ".cx";

    private CxPaths() {
    }

    public static Path cxDir(Path workspace) {
        return workspace.resolve(CX_DIR);
    }

    public static Path tasksDir(Path workspace) {
        return cxDir(workspace).resolve("tasks");
    }

    public static Path taskDir(Path workspace, String taskId) {
        return tasksDir(workspace).resolve(taskId);
    }

    public static Path checkpointsDir(Path workspace, String taskId) {
        return taskDir(workspace, taskId).resolve("checkpoints");
    }

    public static Path restoresDir(Path workspace, String taskId) {
        return taskDir(workspace, taskId).resolve("restores");
    }

    public static Path restoreDir(Path workspace, String taskId, String restoreId) {
        return restoresDir(workspace, taskId).resolve(restoreId);
    }
}
