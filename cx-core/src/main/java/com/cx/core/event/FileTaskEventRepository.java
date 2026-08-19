package com.cx.core.event;

import com.cx.common.CxPaths;
import com.cx.common.FileSupport;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cx.core.task.Task;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class FileTaskEventRepository {
    private final Path workspace;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public FileTaskEventRepository(Path workspace) {
        this.workspace = workspace;
    }

    public TaskEvent append(Task task, TaskEventType type, String summary, String referenceId) {
        TaskEvent event = new TaskEvent();
        event.setId(nextId(task.getId()));
        event.setTaskId(task.getId());
        event.setType(type);
        event.setTimestamp(System.currentTimeMillis());
        event.setSummary(normalize(summary));
        event.setReferenceId(normalize(referenceId));
        append(event);
        return event;
    }

    public void append(TaskEvent event) {
        if (event == null || isBlank(event.getTaskId())) {
            throw new IllegalArgumentException("任务事件必须包含任务 ID");
        }
        if (event.getType() == null) {
            throw new IllegalArgumentException("任务事件必须包含事件类型");
        }
        try {
            String line = objectMapper.writeValueAsString(event) + System.lineSeparator();
            Path file = CxPaths.eventsFile(workspace, event.getTaskId());
            FileSupport.ensureDirectory(file.getParent());
            Files.write(file, line.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException("追加任务事件失败: " + event.getTaskId(), e);
        }
    }

    public List<TaskEvent> list(String taskId) {
        if (isBlank(taskId)) {
            return Collections.emptyList();
        }
        Path file = CxPaths.eventsFile(workspace, taskId);
        if (!Files.exists(file)) {
            return Collections.emptyList();
        }
        try {
            List<TaskEvent> events = new ArrayList<TaskEvent>();
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (int index = 0; index < lines.size(); index++) {
                if (lines.get(index).trim().length() == 0) {
                    continue;
                }
                try {
                    events.add(objectMapper.readValue(lines.get(index), TaskEvent.class));
                } catch (IOException e) {
                    throw new IllegalStateException("读取任务事件失败，第 " + (index + 1) + " 行: " + file, e);
                }
            }
            return events;
        } catch (IOException e) {
            throw new IllegalStateException("读取任务事件失败: " + file, e);
        }
    }

    public List<TaskEvent> query(String taskId, Set<TaskEventType> types,
                                 String referenceId, Long since, Long until) {
        List<TaskEvent> matched = new ArrayList<TaskEvent>();
        for (TaskEvent event : list(taskId)) {
            if (types != null && !types.isEmpty() && !types.contains(event.getType())) {
                continue;
            }
            if (!isBlank(referenceId) && !referenceId.equals(event.getReferenceId())) {
                continue;
            }
            if (since != null && event.getTimestamp() < since) {
                continue;
            }
            if (until != null && event.getTimestamp() > until) {
                continue;
            }
            matched.add(event);
        }
        return matched;
    }

    public TaskEventLogCheckResult check(String taskId) {
        if (isBlank(taskId)) {
            throw new IllegalArgumentException("任务 ID 不能为空");
        }
        Path file = CxPaths.eventsFile(workspace, taskId);
        if (!Files.exists(file)) {
            return TaskEventLogCheckResult.passed(0);
        }
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            int eventCount = 0;
            for (int index = 0; index < lines.size(); index++) {
                String line = lines.get(index);
                if (line.trim().length() == 0) {
                    continue;
                }
                TaskEvent event;
                try {
                    event = objectMapper.readValue(line, TaskEvent.class);
                } catch (IOException e) {
                    return TaskEventLogCheckResult.failed(eventCount, index + 1, "JSON 格式无效");
                }
                if (event == null) {
                    return TaskEventLogCheckResult.failed(eventCount, index + 1, "事件内容无效");
                }
                String expectedId = String.format("EVT-%03d", eventCount + 1);
                if (!expectedId.equals(event.getId())) {
                    return TaskEventLogCheckResult.failed(eventCount, index + 1,
                            "事件 ID 应为 " + expectedId + "，实际为 " + printable(event.getId()));
                }
                if (!taskId.equals(event.getTaskId())) {
                    return TaskEventLogCheckResult.failed(eventCount, index + 1, "事件任务 ID 与当前任务不一致");
                }
                if (event.getType() == null) {
                    return TaskEventLogCheckResult.failed(eventCount, index + 1, "事件类型不能为空");
                }
                if (event.getTimestamp() <= 0) {
                    return TaskEventLogCheckResult.failed(eventCount, index + 1, "事件时间戳必须为正数");
                }
                eventCount++;
            }
            return TaskEventLogCheckResult.passed(eventCount);
        } catch (IOException e) {
            throw new IllegalStateException("读取任务事件失败: " + file, e);
        }
    }

    private String nextId(String taskId) {
        return String.format("EVT-%03d", list(taskId).size() + 1);
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private String printable(String value) {
        if (isBlank(value)) {
            return "(空)";
        }
        return value.matches("EVT-\\d+") ? value : "格式错误";
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().length() == 0;
    }
}
