package com.cx.core;

import com.cx.core.checkpoint.Checkpoint;
import com.cx.core.checkpoint.FileCheckpointRepository;
import com.cx.core.context.ContextBuildResult;
import com.cx.core.context.ContextBuilder;
import com.cx.core.context.ContextItem;
import com.cx.core.context.ContextType;
import com.cx.core.decision.Decision;
import com.cx.core.resume.ResumePromptBuilder;
import com.cx.core.resume.ResumeState;
import com.cx.core.task.FileTaskRepository;
import com.cx.core.task.Task;
import com.cx.core.task.TaskService;
import com.cx.core.task.TaskStatus;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TaskCheckpointResumeTest {

    @Test
    public void createTaskCheckpointAndResumePrompt() throws Exception {
        Path workspace = Files.createTempDirectory("cx-core-test");
        TaskService taskService = new TaskService(new FileTaskRepository(workspace));

        Task task = taskService.create("修复订单重复提交", "修复订单接口高并发重复提交问题");
        task.setStatus(TaskStatus.IMPLEMENTING);
        task.getConstraints().add("JDK8");
        task.getCompleted().add("定位重复提交入口");
        task.getPending().add("补充并发测试");
        task.setCurrentStep("integration-test");
        task.setNextAction("执行并发测试");
        task.setScopeIncludes(Arrays.asList("src/main/java/order/**", "src/test/java/order/**"));
        task.setScopeExcludes(Arrays.asList("src/main/java/payment/**"));
        taskService.save(task);

        FileCheckpointRepository checkpointRepository = new FileCheckpointRepository(workspace);
        Checkpoint checkpoint = checkpointRepository.create(
                task,
                "feature/order-idempotent",
                "abc123",
                "dirty",
                "MODIFY README.md",
                "diff --git a/README.md b/README.md");

        ResumeState state = ResumeState.compare(checkpoint, "feature/order-idempotent", "abc123", "dirty");
        String prompt = new ResumePromptBuilder().build(task, checkpoint, state);

        assertTrue(task.getId().matches("TASK-[0-9]{8}-001"));
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(task.getId()).resolve("task.yaml")));
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(task.getId()).resolve("checkpoints").resolve(checkpoint.getId() + ".yaml")));
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(task.getId()).resolve("checkpoints").resolve(checkpoint.getId() + "-changes.txt")));
        assertTrue(Files.exists(workspace.resolve(".cx/tasks").resolve(task.getId()).resolve("checkpoints").resolve(checkpoint.getId() + "-diff.patch")));
        assertTrue(prompt.contains("修复订单接口高并发重复提交问题"));
        assertTrue(prompt.contains("定位重复提交入口"));
        assertTrue(prompt.contains("补充并发测试"));
        assertTrue(prompt.contains("JDK8"));
        assertTrue(prompt.contains("feature/order-idempotent"));
        assertTrue(prompt.contains("dirty"));
        assertTrue(prompt.contains("Git 状态一致"));
    }

    @Test
    public void resumePromptWarnsWhenCurrentGitStateDiffersFromCheckpoint() throws Exception {
        Checkpoint checkpoint = new Checkpoint();
        checkpoint.setGitBranch("feature/order-idempotent");
        checkpoint.setGitCommit("abc123");
        checkpoint.setGitDirtyState("dirty");

        ResumeState state = ResumeState.compare(checkpoint, "feature/other", "def456", "clean");

        assertTrue(state.hasMismatch());
        assertTrue(state.describe().contains("分支不一致"));
        assertTrue(state.describe().contains("提交不一致"));
        assertTrue(state.describe().contains("工作区状态不一致"));
    }

    @Test
    public void resumePromptPlacesBudgetedContextBetweenStateAndGitStatus() {
        Task task = new Task();
        task.setId("TASK-20260818-001");
        task.setGoal("验证恢复上下文注入顺序");
        task.setCurrentStep("resume-test");
        task.setNextAction("检查 Git 状态");

        Checkpoint checkpoint = new Checkpoint();
        checkpoint.setId("CP-001");
        checkpoint.setGitBranch("master");
        checkpoint.setGitCommit("abc123");
        checkpoint.setGitDirtyState("clean");

        ContextItem contextItem = new ContextItem();
        contextItem.setId("CTX-001");
        contextItem.setType(ContextType.CONSTRAINT);
        contextItem.setPriority(2);
        contextItem.setSource("test");
        contextItem.setContent("保持 JDK8 兼容");
        contextItem.setTimestamp(1L);

        Decision decision = new Decision();
        decision.setId("DEC-001");
        decision.setTopic("构建策略");
        decision.setDecision("使用 Maven package");
        decision.setTimestamp(2L);

        ContextBuildResult result = new ContextBuilder().build(
                Collections.singletonList(contextItem), Collections.singletonList(decision), 12000);
        ResumeState state = ResumeState.compare(checkpoint, "master", "abc123", "clean");
        String prompt = new ResumePromptBuilder().build(task, checkpoint, state, result);

        int currentState = prompt.indexOf("## 当前状态");
        int decisions = prompt.indexOf("## 已确认决策");
        int context = prompt.indexOf("## 任务补充上下文");
        int budget = prompt.indexOf("## 补充上下文预算");
        int gitStatus = prompt.indexOf("## Git 状态");

        assertTrue(currentState >= 0);
        assertTrue(decisions > currentState);
        assertTrue(context > decisions);
        assertTrue(budget > context);
        assertTrue(gitStatus > budget);
        assertTrue(prompt.contains("DEC-001"));
        assertTrue(prompt.contains("CTX-001"));
    }
}
