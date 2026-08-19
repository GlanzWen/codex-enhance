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

    public static Path contextsDir(Path workspace, String taskId) {
        return taskDir(workspace, taskId).resolve("context");
    }

    public static Path contextFile(Path workspace, String taskId, String contextId) {
        return contextsDir(workspace, taskId).resolve(contextId + ".yaml");
    }

    public static Path decisionsDir(Path workspace, String taskId) {
        return taskDir(workspace, taskId).resolve("decisions");
    }

    public static Path historyDir(Path workspace, String taskId) {
        return taskDir(workspace, taskId).resolve("history");
    }

    public static Path eventsFile(Path workspace, String taskId) {
        return historyDir(workspace, taskId).resolve("events.jsonl");
    }

    public static Path decisionFile(Path workspace, String taskId, String decisionId) {
        return decisionsDir(workspace, taskId).resolve(decisionId + ".yaml");
    }

    public static Path restoresDir(Path workspace, String taskId) {
        return taskDir(workspace, taskId).resolve("restores");
    }

    public static Path verificationsDir(Path workspace, String taskId) {
        return taskDir(workspace, taskId).resolve("verifications");
    }

    public static Path verificationFile(Path workspace, String taskId, String verificationId) {
        return verificationsDir(workspace, taskId).resolve(verificationId + ".yaml");
    }

    public static Path restoreDir(Path workspace, String taskId, String restoreId) {
        return restoresDir(workspace, taskId).resolve(restoreId);
    }
}
