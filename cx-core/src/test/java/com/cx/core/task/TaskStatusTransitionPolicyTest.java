package com.cx.core.task;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class TaskStatusTransitionPolicyTest {

    @Test
    public void validatesExactlyTheApprovedTransitionTable() {
        TaskStatusTransitionPolicy policy = new TaskStatusTransitionPolicy();
        for (TaskStatus current : TaskStatus.values()) {
            for (TaskStatus target : TaskStatus.values()) {
                boolean expectedAllowed = isExpectedAllowed(current, target);
                try {
                    policy.validate(current, target);
                    if (!expectedAllowed) {
                        fail("应拒绝状态迁移: " + current + " -> " + target);
                    }
                } catch (IllegalArgumentException e) {
                    if (expectedAllowed) {
                        fail("应允许状态迁移: " + current + " -> " + target);
                    }
                    assertEquals("不允许任务状态迁移: " + current + " -> " + target, e.getMessage());
                }
            }
        }
    }

    private boolean isExpectedAllowed(TaskStatus current, TaskStatus target) {
        if (current == target) {
            return true;
        }
        switch (current) {
            case CREATED:
                return target == TaskStatus.ANALYZING || target == TaskStatus.PAUSED || target == TaskStatus.FAILED;
            case ANALYZING:
                return target == TaskStatus.PLANNING || target == TaskStatus.PAUSED || target == TaskStatus.FAILED;
            case PLANNING:
                return target == TaskStatus.IMPLEMENTING || target == TaskStatus.PAUSED || target == TaskStatus.FAILED;
            case IMPLEMENTING:
                return target == TaskStatus.TESTING || target == TaskStatus.PAUSED || target == TaskStatus.FAILED;
            case TESTING:
                return target == TaskStatus.IMPLEMENTING || target == TaskStatus.REVIEWING
                        || target == TaskStatus.PAUSED || target == TaskStatus.FAILED;
            case REVIEWING:
                return target == TaskStatus.IMPLEMENTING || target == TaskStatus.COMPLETED
                        || target == TaskStatus.PAUSED || target == TaskStatus.FAILED;
            case PAUSED:
                return target == TaskStatus.ANALYZING || target == TaskStatus.PLANNING
                        || target == TaskStatus.IMPLEMENTING || target == TaskStatus.TESTING
                        || target == TaskStatus.REVIEWING || target == TaskStatus.FAILED;
            case FAILED:
                return target == TaskStatus.ANALYZING;
            case COMPLETED:
            default:
                return false;
        }
    }
}
