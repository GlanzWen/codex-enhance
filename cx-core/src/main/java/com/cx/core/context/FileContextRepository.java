package com.cx.core.context;

import com.cx.common.CxPaths;
import com.cx.common.YamlSupport;
import com.cx.core.task.Task;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class FileContextRepository {
    private final Path workspace;

    public FileContextRepository(Path workspace) {
        this.workspace = workspace;
    }

    public ContextItem create(Task task, ContextType type, int priority, String source, String content) {
        ContextItem item = new ContextItem();
        item.setId(nextId(task.getId()));
        item.setTaskId(task.getId());
        item.setType(type);
        item.setPriority(priority);
        item.setSource(source);
        item.setContent(content);
        item.setTimestamp(System.currentTimeMillis());
        save(item);
        return item;
    }

    public void save(ContextItem item) {
        YamlSupport.write(CxPaths.contextFile(workspace, item.getTaskId(), item.getId()), item);
    }

    public List<ContextItem> list(String taskId) {
        Path directory = CxPaths.contextsDir(workspace, taskId);
        if (!Files.exists(directory)) {
            return Collections.emptyList();
        }
        List<ContextItem> items = new ArrayList<ContextItem>();
        try {
            for (Path file : Files.newDirectoryStream(directory, "*.yaml")) {
                items.add(YamlSupport.read(file, ContextItem.class));
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取任务上下文失败: " + directory, e);
        }
        Collections.sort(items, new Comparator<ContextItem>() {
            public int compare(ContextItem left, ContextItem right) {
                int priority = Integer.compare(left.getPriority(), right.getPriority());
                if (priority != 0) {
                    return priority;
                }
                int timestamp = Long.compare(left.getTimestamp(), right.getTimestamp());
                if (timestamp != 0) {
                    return timestamp;
                }
                return left.getId().compareTo(right.getId());
            }
        });
        return items;
    }

    private String nextId(String taskId) {
        return String.format("CTX-%03d", list(taskId).size() + 1);
    }
}
