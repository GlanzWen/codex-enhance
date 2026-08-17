package com.cx.core.task;

import java.util.List;

public interface TaskRepository {
    void save(Task task);

    Task findById(String taskId);

    Task findCurrent();

    List<Task> findAll();
}
