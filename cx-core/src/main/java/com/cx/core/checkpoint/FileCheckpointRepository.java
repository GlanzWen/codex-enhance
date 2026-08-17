package com.cx.core.checkpoint;

import com.cx.common.CxPaths;
import com.cx.common.FileSupport;
import com.cx.common.YamlSupport;
import com.cx.core.task.Task;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class FileCheckpointRepository {
    private static final String CHECKPOINT_ID_PATTERN = "CP-[0-9]{3,}";

    private final Path workspace;

    public FileCheckpointRepository(Path workspace) {
        this.workspace = workspace;
    }

    public Checkpoint create(Task task, String gitBranch, String gitCommit, String gitDirtyState) {
        return create(task, gitBranch, gitCommit, gitDirtyState, "", "");
    }

    public Checkpoint create(Task task,
                             String gitBranch,
                             String gitCommit,
                             String gitDirtyState,
                             String changesText,
                             String diffPatch) {
        return create(task, gitBranch, gitCommit, gitDirtyState, changesText, diffPatch,
                CheckpointKind.NORMAL, null);
    }

    public Checkpoint createPreRestore(Task task,
                                       String gitBranch,
                                       String gitCommit,
                                       String gitDirtyState,
                                       String changesText,
                                       String diffPatch,
                                       String targetCheckpointId) {
        return create(task, gitBranch, gitCommit, gitDirtyState, changesText, diffPatch,
                CheckpointKind.PRE_RESTORE, targetCheckpointId);
    }

    private Checkpoint create(Task task,
                              String gitBranch,
                              String gitCommit,
                              String gitDirtyState,
                              String changesText,
                              String diffPatch,
                              CheckpointKind kind,
                              String relatedCheckpointId) {
        Checkpoint checkpoint = new Checkpoint();
        checkpoint.setId(nextCheckpointId(task.getId()));
        checkpoint.setTaskId(task.getId());
        checkpoint.setTimestamp(System.currentTimeMillis());
        checkpoint.setStatus(task.getStatus());
        checkpoint.setCurrentStep(task.getCurrentStep());
        checkpoint.setNextAction(task.getNextAction());
        checkpoint.setGitBranch(gitBranch);
        checkpoint.setGitCommit(gitCommit);
        checkpoint.setGitDirtyState(gitDirtyState);
        checkpoint.setKind(kind);
        checkpoint.setRelatedCheckpointId(relatedCheckpointId);
        checkpoint.setCompleted(new ArrayList<String>(task.getCompleted()));
        checkpoint.setPending(new ArrayList<String>(task.getPending()));
        save(checkpoint);
        saveCompanionFiles(checkpoint, changesText, diffPatch);
        return checkpoint;
    }

    public void save(Checkpoint checkpoint) {
        Path file = CxPaths.checkpointsDir(workspace, checkpoint.getTaskId()).resolve(checkpoint.getId() + ".yaml");
        YamlSupport.write(file, checkpoint);
    }

    public Checkpoint latest(String taskId) {
        List<Checkpoint> checkpoints = list(taskId);
        return checkpoints.isEmpty() ? null : checkpoints.get(checkpoints.size() - 1);
    }

    public Checkpoint find(String taskId, String checkpointId) {
        if (!isValidCheckpointId(checkpointId)) {
            return null;
        }
        Path file = CxPaths.checkpointsDir(workspace, taskId).resolve(checkpointId + ".yaml");
        if (!Files.exists(file)) {
            return null;
        }
        return YamlSupport.read(file, Checkpoint.class);
    }

    public String readChanges(Checkpoint checkpoint) {
        return FileSupport.readString(changesFile(checkpoint));
    }

    public String readDiff(Checkpoint checkpoint) {
        return FileSupport.readString(diffFile(checkpoint));
    }

    public Path changesFile(Checkpoint checkpoint) {
        return CxPaths.checkpointsDir(workspace, checkpoint.getTaskId()).resolve(checkpoint.getId() + "-changes.txt");
    }

    public Path diffFile(Checkpoint checkpoint) {
        return CxPaths.checkpointsDir(workspace, checkpoint.getTaskId()).resolve(checkpoint.getId() + "-diff.patch");
    }

    public List<Checkpoint> list(String taskId) {
        Path checkpointsDir = CxPaths.checkpointsDir(workspace, taskId);
        if (!Files.exists(checkpointsDir)) {
            return Collections.emptyList();
        }
        List<Checkpoint> checkpoints = new ArrayList<Checkpoint>();
        try {
            for (Path file : Files.newDirectoryStream(checkpointsDir, "*.yaml")) {
                checkpoints.add(YamlSupport.read(file, Checkpoint.class));
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取 checkpoint 失败: " + checkpointsDir, e);
        }
        Collections.sort(checkpoints, new Comparator<Checkpoint>() {
            public int compare(Checkpoint left, Checkpoint right) {
                return left.getId().compareTo(right.getId());
            }
        });
        return checkpoints;
    }

    private String nextCheckpointId(String taskId) {
        List<Checkpoint> checkpoints = list(taskId);
        return String.format("CP-%03d", checkpoints.size() + 1);
    }

    private void saveCompanionFiles(Checkpoint checkpoint, String changesText, String diffPatch) {
        FileSupport.writeString(changesFile(checkpoint), nullToEmpty(changesText));
        FileSupport.writeString(diffFile(checkpoint), nullToEmpty(diffPatch));
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private boolean isValidCheckpointId(String checkpointId) {
        return checkpointId != null && checkpointId.matches(CHECKPOINT_ID_PATTERN);
    }
}
