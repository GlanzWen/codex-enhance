package com.cx.core.task;

import com.cx.common.CxPaths;
import com.cx.common.FileSupport;
import com.cx.common.YamlSupport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class FileTaskRepository implements TaskRepository {
    private final Path workspace;

    public FileTaskRepository(Path workspace) {
        this.workspace = workspace;
    }

    public void save(Task task) {
        Path taskDir = CxPaths.taskDir(workspace, task.getId());
        FileSupport.ensureDirectory(taskDir);
        YamlSupport.write(taskDir.resolve("task.yaml"), task);
        FileSupport.writeString(CxPaths.cxDir(workspace).resolve("current-task"), task.getId());
    }

    public Task findById(String taskId) {
        Path taskFile = CxPaths.taskDir(workspace, taskId).resolve("task.yaml");
        if (!Files.exists(taskFile)) {
            return null;
        }
        return YamlSupport.read(taskFile, Task.class);
    }

    public Task findCurrent() {
        Path current = CxPaths.cxDir(workspace).resolve("current-task");
        if (!Files.exists(current)) {
            List<Task> tasks = findAll();
            return tasks.isEmpty() ? null : tasks.get(tasks.size() - 1);
        }
        try {
            String taskId = new String(Files.readAllBytes(current), StandardCharsets.UTF_8).trim();
            return findById(taskId);
        } catch (IOException e) {
            throw new IllegalStateException("读取当前任务失败: " + current, e);
        }
    }

    public List<Task> findAll() {
        Path tasksDir = CxPaths.tasksDir(workspace);
        if (!Files.exists(tasksDir)) {
            return Collections.emptyList();
        }
        List<Task> tasks = new ArrayList<Task>();
        try {
            for (Path taskDir : Files.newDirectoryStream(tasksDir)) {
                Path taskFile = taskDir.resolve("task.yaml");
                if (Files.exists(taskFile)) {
                    tasks.add(YamlSupport.read(taskFile, Task.class));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取任务列表失败: " + tasksDir, e);
        }
        Collections.sort(tasks, new Comparator<Task>() {
            public int compare(Task left, Task right) {
                return left.getId().compareTo(right.getId());
            }
        });
        return tasks;
    }
}
