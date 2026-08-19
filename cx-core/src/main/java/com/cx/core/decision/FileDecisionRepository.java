package com.cx.core.decision;

import com.cx.common.CxPaths;
import com.cx.common.YamlSupport;
import com.cx.core.task.Task;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class FileDecisionRepository {
    private final Path workspace;

    public FileDecisionRepository(Path workspace) {
        this.workspace = workspace;
    }

    public Decision create(Task task, String topic, String decision, List<String> reasons, List<String> alternatives) {
        Decision record = new Decision();
        record.setId(nextId(task.getId()));
        record.setTaskId(task.getId());
        record.setTopic(topic);
        record.setDecision(decision);
        record.setReasons(new ArrayList<String>(reasons));
        record.setAlternatives(new ArrayList<String>(alternatives));
        record.setStatus(DecisionStatus.ACTIVE);
        record.setTimestamp(System.currentTimeMillis());
        save(record);
        return record;
    }

    public void save(Decision decision) {
        YamlSupport.write(CxPaths.decisionFile(workspace, decision.getTaskId(), decision.getId()), decision);
    }

    public List<Decision> list(String taskId) {
        Path directory = CxPaths.decisionsDir(workspace, taskId);
        if (!Files.exists(directory)) {
            return Collections.emptyList();
        }
        List<Decision> decisions = new ArrayList<Decision>();
        try {
            for (Path file : Files.newDirectoryStream(directory, "*.yaml")) {
                decisions.add(YamlSupport.read(file, Decision.class));
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取任务决策失败: " + directory, e);
        }
        Collections.sort(decisions, new Comparator<Decision>() {
            public int compare(Decision left, Decision right) {
                return left.getId().compareTo(right.getId());
            }
        });
        return decisions;
    }

    private String nextId(String taskId) {
        return String.format("DEC-%03d", list(taskId).size() + 1);
    }
}
