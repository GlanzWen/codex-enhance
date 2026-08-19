package com.cx.core.context;

import com.cx.core.task.FileTaskRepository;
import com.cx.core.task.Task;
import com.cx.core.task.TaskService;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class FileContextRepositoryTest {

    @Test
    public void persistsTaskScopedContextItemsInPriorityOrder() throws Exception {
        Path workspace = Files.createTempDirectory("cx-context-repository-test");
        TaskService taskService = new TaskService(new FileTaskRepository(workspace));
        Task firstTask = taskService.create("第一个任务", "第一个任务");
        FileContextRepository repository = new FileContextRepository(workspace);

        ContextItem history = repository.create(firstTask, ContextType.HISTORY, 7,
                "manual", "历史线索");
        ContextItem constraint = repository.create(firstTask, ContextType.CONSTRAINT, 2,
                "manual", "保持 JDK8");

        Task secondTask = taskService.create("第二个任务", "第二个任务");
        ContextItem secondTaskContext = repository.create(secondTask, ContextType.TEST, 6,
                "manual", "补充回归测试");
        List<ContextItem> firstTaskItems = repository.list(firstTask.getId());

        assertEquals("CTX-001", history.getId());
        assertEquals("CTX-002", constraint.getId());
        assertEquals("CTX-001", secondTaskContext.getId());
        assertEquals(2, firstTaskItems.size());
        assertEquals("CTX-002", firstTaskItems.get(0).getId());
        assertEquals("CTX-001", firstTaskItems.get(1).getId());
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(firstTask.getId())
                .resolve("context/CTX-001.yaml")));
        assertEquals(1, repository.list(secondTask.getId()).size());
    }
}
