package com.cx.core.resume;

import com.cx.core.checkpoint.Checkpoint;
import com.cx.core.context.ContextBuildResult;
import com.cx.core.context.ContextBuilder;
import com.cx.core.task.Task;

public class ResumePromptBuilder {

    public String build(Task task, Checkpoint checkpoint) {
        return build(task, checkpoint, null, ContextBuildResult.empty(ContextBuilder.DEFAULT_MAX_CHARS));
    }

    public String build(Task task, Checkpoint checkpoint, ResumeState state) {
        return build(task, checkpoint, state, ContextBuildResult.empty(ContextBuilder.DEFAULT_MAX_CHARS));
    }

    public String build(Task task, Checkpoint checkpoint, ResumeState state, ContextBuildResult contextBuildResult) {
        StringBuilder builder = new StringBuilder();
        appendLine(builder, "# CX 恢复 Prompt");
        appendLine(builder, "");
        appendLine(builder, "## 任务");
        appendLine(builder, "任务 ID: " + task.getId());
        appendLine(builder, "标题: " + nullToEmpty(task.getTitle()));
        appendLine(builder, "目标: " + nullToEmpty(task.getGoal()));
        appendLine(builder, "状态: " + task.getStatus());
        appendLine(builder, "");
        appendList(builder, "## 约束", task.getConstraints());
        appendList(builder, "## 允许范围", task.getScope().getInclude());
        appendList(builder, "## 禁止范围", task.getScope().getExclude());
        appendList(builder, "## 已完成", checkpoint.getCompleted());
        appendList(builder, "## 待完成", checkpoint.getPending());
        appendLine(builder, "## Checkpoint");
        appendLine(builder, "Checkpoint ID: " + nullToEmpty(checkpoint.getId()));
        appendLine(builder, "");
        appendLine(builder, "## 当前状态");
        appendLine(builder, "当前步骤: " + nullToEmpty(checkpoint.getCurrentStep()));
        appendLine(builder, "下一步动作: " + nullToEmpty(checkpoint.getNextAction()));
        appendLine(builder, "");
        builder.append(contextBuildResult.toPromptSections());
        appendLine(builder, "");
        appendLine(builder, "## Git 状态");
        appendLine(builder, "分支: " + nullToEmpty(checkpoint.getGitBranch()));
        appendLine(builder, "提交: " + nullToEmpty(checkpoint.getGitCommit()));
        appendLine(builder, "工作区状态: " + nullToEmpty(checkpoint.getGitDirtyState()));
        appendLine(builder, "");
        appendLine(builder, "## 恢复安全检查");
        appendLine(builder, state == null ? "Git 状态未检查" : state.describe());
        appendLine(builder, "");
        appendLine(builder, "## 规则");
        appendLine(builder, "- 继续当前任务，不要重新设计已经确定的方向。");
        appendLine(builder, "- 保持修改范围最小，遵守 SCOPE DENY。");
        appendLine(builder, "- 完成后给出验证结果和剩余风险。");
        return builder.toString();
    }

    private void appendList(StringBuilder builder, String title, Iterable<String> values) {
        appendLine(builder, title);
        boolean empty = true;
        for (String value : values) {
            appendLine(builder, "- " + value);
            empty = false;
        }
        if (empty) {
            appendLine(builder, "- 无");
        }
        appendLine(builder, "");
    }

    private void appendLine(StringBuilder builder, String line) {
        builder.append(line).append(System.lineSeparator());
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
