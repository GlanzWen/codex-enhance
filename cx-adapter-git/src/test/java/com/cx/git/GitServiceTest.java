package com.cx.git;

import org.eclipse.jgit.api.Git;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GitServiceTest {

    @Test
    public void detectModifiedAndAddedFiles() throws Exception {
        Path workspace = Files.createTempDirectory("cx-git-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.commit().setMessage("init").call();

        Files.write(workspace.resolve("README.md"), "hello cx\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(workspace.resolve("src/main/java/order"));
        Files.write(workspace.resolve("src/main/java/order/OrderService.java"), "class OrderService {}\n".getBytes(StandardCharsets.UTF_8));

        JGitService gitService = new JGitService(workspace);
        List<GitFileChange> changes = gitService.getChanges();

        assertFalse(gitService.isClean());
        assertTrue(gitService.getDiff().contains("README.md"));
        assertTrue(contains(changes, "README.md", ChangeType.MODIFY));
        assertTrue(contains(changes, "src/main/java/order/OrderService.java", ChangeType.ADD));
        assertEquals("master", gitService.currentBranch());
    }

    @Test
    public void ignoreCxRuntimeDirectoryByDefault() throws Exception {
        Path workspace = Files.createTempDirectory("cx-git-ignore-cx-test");
        Git git = Git.init().setDirectory(workspace.toFile()).call();
        Files.createDirectories(workspace.resolve(".cx/tasks/TASK-001"));
        Files.write(workspace.resolve("README.md"), "hello\n".getBytes(StandardCharsets.UTF_8));
        Files.write(workspace.resolve(".cx/config.yaml"), "version: 1\n".getBytes(StandardCharsets.UTF_8));
        Files.write(workspace.resolve(".cx/tasks/TASK-001/task.yaml"), "id: TASK-001\n".getBytes(StandardCharsets.UTF_8));
        git.add().addFilepattern("README.md").call();
        git.add().addFilepattern(".cx").call();
        git.commit().setMessage("init").call();

        Files.write(workspace.resolve(".cx/config.yaml"), "version: 2\n".getBytes(StandardCharsets.UTF_8));
        Files.write(workspace.resolve(".cx/tasks/TASK-001/task.yaml"), "id: TASK-001\nstatus: CREATED\n".getBytes(StandardCharsets.UTF_8));
        Files.write(workspace.resolve("README.md"), "hello cx\n".getBytes(StandardCharsets.UTF_8));

        JGitService gitService = new JGitService(workspace);
        List<GitFileChange> changes = gitService.getChanges();
        String diff = gitService.getDiff();

        assertEquals(1, changes.size());
        assertTrue(contains(changes, "README.md", ChangeType.MODIFY));
        assertTrue(diff.contains("diff --git a/README.md b/README.md"));
        assertTrue(diff.contains("+hello cx"));
        assertFalse(diff.contains("Git diff patch unavailable"));
        assertFalse(diff.contains(".cx/config.yaml"));
        assertFalse(diff.contains(".cx/tasks/TASK-001/task.yaml"));
    }

    private boolean contains(List<GitFileChange> changes, String path, ChangeType type) {
        for (GitFileChange change : changes) {
            if (path.equals(change.getPath()) && type == change.getType()) {
                return true;
            }
        }
        return false;
    }
}
