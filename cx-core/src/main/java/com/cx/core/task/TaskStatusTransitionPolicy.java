package com.cx.core.task;

public class TaskStatusTransitionPolicy {

    public void validate(TaskStatus current, TaskStatus target) {
        if (current == null || target == null) {
            throw new IllegalArgumentException("任务状态不能为空");
        }
        if (current == target || isAllowed(current, target)) {
            return;
        }
        throw new IllegalArgumentException("不允许任务状态迁移: " + current.name() + " -> " + target.name());
    }

    private boolean isAllowed(TaskStatus current, TaskStatus target) {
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
