package com.cx.core.checkpoint;

import com.cx.core.task.TaskStatus;

import java.util.ArrayList;
import java.util.List;

public class Checkpoint {
    private String id;
    private String taskId;
    private long timestamp;
    private TaskStatus status;
    private String currentStep;
    private String nextAction;
    private String gitBranch;
    private String gitCommit;
    private String gitDirtyState;
    private CheckpointKind kind = CheckpointKind.NORMAL;
    private String relatedCheckpointId;
    private List<String> completed = new ArrayList<String>();
    private List<String> pending = new ArrayList<String>();

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public String getCurrentStep() {
        return currentStep;
    }

    public void setCurrentStep(String currentStep) {
        this.currentStep = currentStep;
    }

    public String getNextAction() {
        return nextAction;
    }

    public void setNextAction(String nextAction) {
        this.nextAction = nextAction;
    }

    public String getGitBranch() {
        return gitBranch;
    }

    public void setGitBranch(String gitBranch) {
        this.gitBranch = gitBranch;
    }

    public String getGitCommit() {
        return gitCommit;
    }

    public void setGitCommit(String gitCommit) {
        this.gitCommit = gitCommit;
    }

    public String getGitDirtyState() {
        return gitDirtyState;
    }

    public void setGitDirtyState(String gitDirtyState) {
        this.gitDirtyState = gitDirtyState;
    }

    public CheckpointKind getKind() {
        return kind == null ? CheckpointKind.NORMAL : kind;
    }

    public void setKind(CheckpointKind kind) {
        this.kind = kind == null ? CheckpointKind.NORMAL : kind;
    }

    public String getRelatedCheckpointId() {
        return relatedCheckpointId;
    }

    public void setRelatedCheckpointId(String relatedCheckpointId) {
        this.relatedCheckpointId = relatedCheckpointId;
    }

    public List<String> getCompleted() {
        return completed;
    }

    public void setCompleted(List<String> completed) {
        this.completed = completed == null ? new ArrayList<String>() : completed;
    }

    public List<String> getPending() {
        return pending;
    }

    public void setPending(List<String> pending) {
        this.pending = pending == null ? new ArrayList<String>() : pending;
    }
}
