package com.cx.core.task;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class TaskService {
    private final TaskRepository repository;

    public TaskService(TaskRepository repository) {
        this.repository = repository;
    }

    public Task create(String title, String goal) {
        Task task = new Task();
        long now = System.currentTimeMillis();
        task.setId(nextTaskId());
        task.setTitle(title);
        task.setGoal(goal);
        task.setStatus(TaskStatus.CREATED);
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        repository.save(task);
        return task;
    }

    public void save(Task task) {
        task.setUpdatedAt(System.currentTimeMillis());
        repository.save(task);
    }

    public Task current() {
        return repository.findCurrent();
    }

    private String nextTaskId() {
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String prefix = "TASK-" + date + "-";
        List<Task> tasks = repository.findAll();
        int max = 0;
        for (Task task : tasks) {
            String id = task.getId();
            if (id != null && id.startsWith(prefix)) {
                max = Math.max(max, Integer.parseInt(id.substring(prefix.length())));
            }
        }
        return prefix + String.format("%03d", max + 1);
    }
}
