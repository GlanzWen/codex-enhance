package com.cx.core.task;

import java.util.ArrayList;
import java.util.List;

public class Task {
    private String id;
    private String title;
    private String goal;
    private TaskStatus status = TaskStatus.CREATED;
    private TaskScope scope = new TaskScope();
    private List<String> constraints = new ArrayList<String>();
    private List<String> completed = new ArrayList<String>();
    private List<String> pending = new ArrayList<String>();
    private String currentStep;
    private String nextAction;
    private long createdAt;
    private long updatedAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getGoal() {
        return goal;
    }

    public void setGoal(String goal) {
        this.goal = goal;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public TaskScope getScope() {
        return scope;
    }

    public void setScope(TaskScope scope) {
        this.scope = scope == null ? new TaskScope() : scope;
    }

    public List<String> getConstraints() {
        return constraints;
    }

    public void setConstraints(List<String> constraints) {
        this.constraints = constraints == null ? new ArrayList<String>() : constraints;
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

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }

    public void setScopeIncludes(List<String> includes) {
        this.scope.setInclude(includes);
    }

    public void setScopeExcludes(List<String> excludes) {
        this.scope.setExclude(excludes);
    }
}
