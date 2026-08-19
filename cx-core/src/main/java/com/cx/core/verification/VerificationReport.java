package com.cx.core.verification;

import java.util.ArrayList;
import java.util.List;

public class VerificationReport {
    private String id;
    private String taskId;
    private long timestamp;
    private List<VerificationResult> results = new ArrayList<VerificationResult>();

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

    public List<VerificationResult> getResults() {
        return results;
    }

    public void setResults(List<VerificationResult> results) {
        this.results = results == null ? new ArrayList<VerificationResult>() : results;
    }

    public boolean isPassed() {
        if (results.isEmpty()) {
            return false;
        }
        for (VerificationResult result : results) {
            if (result.getStatus() == VerificationStatus.FAIL) {
                return false;
            }
        }
        return true;
    }
}
