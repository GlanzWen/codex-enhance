package com.cx.core.decision;

import java.util.ArrayList;
import java.util.List;

public class Decision {
    private String id;
    private String taskId;
    private String topic;
    private String decision;
    private List<String> reasons = new ArrayList<String>();
    private List<String> alternatives = new ArrayList<String>();
    private DecisionStatus status = DecisionStatus.ACTIVE;
    private long timestamp;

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

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public String getDecision() {
        return decision;
    }

    public void setDecision(String decision) {
        this.decision = decision;
    }

    public List<String> getReasons() {
        return reasons;
    }

    public void setReasons(List<String> reasons) {
        this.reasons = reasons == null ? new ArrayList<String>() : reasons;
    }

    public List<String> getAlternatives() {
        return alternatives;
    }

    public void setAlternatives(List<String> alternatives) {
        this.alternatives = alternatives == null ? new ArrayList<String>() : alternatives;
    }

    public DecisionStatus getStatus() {
        return status == null ? DecisionStatus.ACTIVE : status;
    }

    public void setStatus(DecisionStatus status) {
        this.status = status == null ? DecisionStatus.ACTIVE : status;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}
