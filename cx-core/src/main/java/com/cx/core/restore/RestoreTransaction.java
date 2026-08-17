package com.cx.core.restore;

import java.util.ArrayList;
import java.util.List;

public class RestoreTransaction {
    private String id;
    private String taskId;
    private String sourceCheckpointId;
    private String preRestoreCheckpointId;
    private long timestamp;
    private boolean applied;
    private boolean rolledBack;
    private List<RestoreFileSnapshot> files = new ArrayList<RestoreFileSnapshot>();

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

    public String getSourceCheckpointId() {
        return sourceCheckpointId;
    }

    public void setSourceCheckpointId(String sourceCheckpointId) {
        this.sourceCheckpointId = sourceCheckpointId;
    }

    public String getPreRestoreCheckpointId() {
        return preRestoreCheckpointId;
    }

    public void setPreRestoreCheckpointId(String preRestoreCheckpointId) {
        this.preRestoreCheckpointId = preRestoreCheckpointId;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public boolean isApplied() {
        return applied;
    }

    public void setApplied(boolean applied) {
        this.applied = applied;
    }

    public boolean isRolledBack() {
        return rolledBack;
    }

    public void setRolledBack(boolean rolledBack) {
        this.rolledBack = rolledBack;
    }

    public List<RestoreFileSnapshot> getFiles() {
        return files;
    }

    public void setFiles(List<RestoreFileSnapshot> files) {
        this.files = files == null ? new ArrayList<RestoreFileSnapshot>() : files;
    }
}
