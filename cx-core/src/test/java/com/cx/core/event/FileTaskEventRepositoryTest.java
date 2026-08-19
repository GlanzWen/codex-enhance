package com.cx.core.event;

import com.cx.common.CxPaths;
import com.cx.core.task.FileTaskRepository;
import com.cx.core.task.Task;
import com.cx.core.task.TaskService;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.EnumSet;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class FileTaskEventRepositoryTest {

    @Test
    public void appendsTaskScopedJsonLinesInStableOrder() throws Exception {
        Path workspace = Files.createTempDirectory("cx-event-test");
        TaskService taskService = new TaskService(new FileTaskRepository(workspace));
        Task firstTask = taskService.create("第一个任务", "记录事件");
        Task secondTask = taskService.create("第二个任务", "隔离事件");
        FileTaskEventRepository repository = new FileTaskEventRepository(workspace);

        TaskEvent first = repository.append(firstTask, TaskEventType.TASK_CREATED, "任务已创建", firstTask.getId());
        TaskEvent second = repository.append(firstTask, TaskEventType.CHECKPOINT_CREATED, "创建 checkpoint", "CP-001");
        repository.append(secondTask, TaskEventType.TASK_CREATED, "任务已创建", secondTask.getId());

        List<TaskEvent> events = repository.list(firstTask.getId());

        assertEquals("EVT-001", first.getId());
        assertEquals("EVT-002", second.getId());
        assertEquals(2, events.size());
        assertEquals(TaskEventType.TASK_CREATED, events.get(0).getType());
        assertEquals("CP-001", events.get(1).getReferenceId());
        assertEquals(1, repository.list(secondTask.getId()).size());
        Path file = CxPaths.eventsFile(workspace, firstTask.getId());
        assertTrue(Files.exists(file));
        assertEquals(2, Files.readAllLines(file, StandardCharsets.UTF_8).size());
    }

    @Test
    public void queriesEventsByTypeReferenceAndInclusiveTimeRange() throws Exception {
        Path workspace = Files.createTempDirectory("cx-event-query-test");
        TaskService taskService = new TaskService(new FileTaskRepository(workspace));
        Task task = taskService.create("查询任务", "筛选事件");
        FileTaskEventRepository repository = new FileTaskEventRepository(workspace);

        repository.append(event("EVT-001", task, TaskEventType.TASK_CREATED, 1000L, "TASK-001"));
        repository.append(event("EVT-002", task, TaskEventType.CONTEXT_ADDED, 2000L, "CTX-001"));
        repository.append(event("EVT-003", task, TaskEventType.CHECKPOINT_CREATED, 3000L, "CP-001"));

        List<TaskEvent> events = repository.query(task.getId(),
                EnumSet.of(TaskEventType.CONTEXT_ADDED, TaskEventType.CHECKPOINT_CREATED),
                "", 2000L, 3000L);

        assertEquals(2, events.size());
        assertEquals("EVT-002", events.get(0).getId());
        assertEquals("EVT-003", events.get(1).getId());
    }

    @Test
    public void checksWellFormedTaskEventLog() throws Exception {
        Path workspace = Files.createTempDirectory("cx-event-check-valid-test");
        TaskService taskService = new TaskService(new FileTaskRepository(workspace));
        Task task = taskService.create("校验任务", "检查日志");
        FileTaskEventRepository repository = new FileTaskEventRepository(workspace);

        repository.append(event("EVT-001", task, TaskEventType.TASK_CREATED, 1000L, task.getId()));
        repository.append(event("EVT-002", task, TaskEventType.CHECKPOINT_CREATED, 2000L, "CP-001"));

        Object result = check(repository, task.getId());

        assertTrue(checkPassed(result));
        assertEquals(2, checkEventCount(result));
        assertEquals(0, checkLineNumber(result));
    }

    @Test
    public void reportsFirstEventIdSequenceViolationWithPhysicalLineNumber() throws Exception {
        Path workspace = Files.createTempDirectory("cx-event-check-sequence-test");
        TaskService taskService = new TaskService(new FileTaskRepository(workspace));
        Task task = taskService.create("校验任务", "检查编号");
        FileTaskEventRepository repository = new FileTaskEventRepository(workspace);

        repository.append(event("EVT-001", task, TaskEventType.TASK_CREATED, 1000L, task.getId()));
        repository.append(event("EVT-003", task, TaskEventType.CHECKPOINT_CREATED, 2000L, "CP-001"));

        Object result = check(repository, task.getId());

        assertTrue(!checkPassed(result));
        assertEquals(1, checkEventCount(result));
        assertEquals(2, checkLineNumber(result));
        assertEquals("事件 ID 应为 EVT-002，实际为 EVT-003", checkMessage(result));
    }

    @Test
    public void reportsUnsafeEventIdAsFormatErrorWithoutExposingItsContent() throws Exception {
        Path workspace = Files.createTempDirectory("cx-event-check-unsafe-id-test");
        TaskService taskService = new TaskService(new FileTaskRepository(workspace));
        Task task = taskService.create("校验任务", "检查编号内容");
        FileTaskEventRepository repository = new FileTaskEventRepository(workspace);

        repository.append(event("不应输出的编号内容", task, TaskEventType.TASK_CREATED, 1000L, task.getId()));

        Object result = check(repository, task.getId());

        assertTrue(!checkPassed(result));
        assertEquals(0, checkEventCount(result));
        assertEquals(1, checkLineNumber(result));
        assertEquals("事件 ID 应为 EVT-001，实际为 格式错误", checkMessage(result));
    }

    @Test
    public void reportsMalformedJsonWithoutExposingEventContent() throws Exception {
        Path workspace = Files.createTempDirectory("cx-event-check-json-test");
        TaskService taskService = new TaskService(new FileTaskRepository(workspace));
        Task task = taskService.create("校验任务", "检查 JSON");
        FileTaskEventRepository repository = new FileTaskEventRepository(workspace);

        repository.append(event("EVT-001", task, TaskEventType.TASK_CREATED, 1000L, task.getId()));
        Files.write(CxPaths.eventsFile(workspace, task.getId()), "{\"id\":\"敏感值".getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.APPEND);

        Object result = check(repository, task.getId());

        assertTrue(!checkPassed(result));
        assertEquals(1, checkEventCount(result));
        assertEquals(2, checkLineNumber(result));
        assertEquals("JSON 格式无效", checkMessage(result));
    }

    private Object check(FileTaskEventRepository repository, String taskId) throws Exception {
        try {
            return FileTaskEventRepository.class.getMethod("check", String.class).invoke(repository, taskId);
        } catch (NoSuchMethodException e) {
            fail("缺少事件日志校验入口: check");
            return null;
        }
    }

    private boolean checkPassed(Object result) throws Exception {
        return ((Boolean) result.getClass().getMethod("isPassed").invoke(result)).booleanValue();
    }

    private int checkEventCount(Object result) throws Exception {
        return ((Integer) result.getClass().getMethod("getEventCount").invoke(result)).intValue();
    }

    private int checkLineNumber(Object result) throws Exception {
        return ((Integer) result.getClass().getMethod("getLineNumber").invoke(result)).intValue();
    }

    private String checkMessage(Object result) throws Exception {
        return (String) result.getClass().getMethod("getMessage").invoke(result);
    }

    private TaskEvent event(String id, Task task, TaskEventType type, long timestamp, String referenceId) {
        TaskEvent event = new TaskEvent();
        event.setId(id);
        event.setTaskId(task.getId());
        event.setType(type);
        event.setTimestamp(timestamp);
        event.setSummary(type.name());
        event.setReferenceId(referenceId);
        return event;
    }
}
