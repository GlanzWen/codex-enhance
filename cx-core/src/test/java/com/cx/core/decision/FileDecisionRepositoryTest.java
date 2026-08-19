package com.cx.core.decision;

import com.cx.core.task.FileTaskRepository;
import com.cx.core.task.Task;
import com.cx.core.task.TaskService;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class FileDecisionRepositoryTest {

    @Test
    public void persistsDecisionsWithTaskScopedIds() throws Exception {
        Path workspace = Files.createTempDirectory("cx-decision-repository-test");
        TaskService taskService = new TaskService(new FileTaskRepository(workspace));
        Task firstTask = taskService.create("第一个任务", "第一个任务");
        FileDecisionRepository repository = new FileDecisionRepository(workspace);

        Decision first = repository.create(firstTask, "幂等方案", "使用 Redis Lua",
                Arrays.asList("复用现有组件"), Arrays.asList("数据库唯一索引"));
        Decision second = repository.create(firstTask, "测试策略", "执行 Maven package",
                Collections.<String>emptyList(), Collections.<String>emptyList());
        Task secondTask = taskService.create("第二个任务", "第二个任务");
        Decision isolated = repository.create(secondTask, "构建策略", "使用 Maven test",
                Collections.<String>emptyList(), Collections.<String>emptyList());

        assertEquals("DEC-001", first.getId());
        assertEquals("DEC-002", second.getId());
        assertEquals("DEC-001", isolated.getId());
        assertEquals(2, repository.list(firstTask.getId()).size());
        assertEquals("DEC-001", repository.list(firstTask.getId()).get(0).getId());
        assertEquals("DEC-002", repository.list(firstTask.getId()).get(1).getId());
        assertEquals(DecisionStatus.ACTIVE, first.getStatus());
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(firstTask.getId())
                .resolve("decisions/DEC-001.yaml")));
    }
}
