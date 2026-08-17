package com.cx.git;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.Status;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.errors.IncorrectObjectTypeException;
import org.eclipse.jgit.errors.MissingObjectException;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.treewalk.filter.TreeFilter;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class JGitService implements GitService {
    private final Path workspace;

    public JGitService(Path workspace) {
        this.workspace = workspace;
    }

    public String currentBranch() {
        Repository repository = openRepository();
        try {
            return repository.getBranch();
        } catch (IOException e) {
            throw new IllegalStateException("读取 Git 分支失败", e);
        } finally {
            repository.close();
        }
    }

    public String currentCommit() {
        Repository repository = openRepository();
        try {
            ObjectId head = repository.resolve("HEAD");
            return head == null ? "" : head.abbreviate(12).name();
        } catch (IOException e) {
            throw new IllegalStateException("读取 Git 提交失败", e);
        } finally {
            repository.close();
        }
    }

    public List<GitFileChange> getChanges() {
        Git git = openGit();
        try {
            Status status = git.status().call();
            List<GitFileChange> changes = new ArrayList<GitFileChange>();
            addAll(changes, status.getAdded(), ChangeType.ADD);
            addAll(changes, status.getChanged(), ChangeType.MODIFY);
            addAll(changes, status.getModified(), ChangeType.MODIFY);
            addAll(changes, status.getRemoved(), ChangeType.DELETE);
            addAll(changes, status.getMissing(), ChangeType.DELETE);
            addAll(changes, status.getUntracked(), ChangeType.ADD);
            return changes;
        } catch (Exception e) {
            throw new IllegalStateException("读取 Git 修改失败", e);
        } finally {
            git.close();
        }
    }

    public String getDiff() {
        Git git = openGit();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            git.diff()
                    .setPathFilter(new ExcludeRuntimePathFilter())
                    .setOutputStream(output)
                    .call();
            return output.toString("UTF-8");
        } catch (Exception e) {
            return fallbackDiffSummary(e);
        } finally {
            git.close();
        }
    }

    public boolean isClean() {
        return getChanges().isEmpty();
    }

    private void addAll(List<GitFileChange> changes, Set<String> paths, ChangeType type) {
        for (String path : paths) {
            if (!isRuntimePath(path)) {
                changes.add(new GitFileChange(path, type));
            }
        }
    }

    private Git openGit() {
        return new Git(openRepository());
    }

    private String fallbackDiffSummary(Exception cause) {
        StringBuilder builder = new StringBuilder();
        builder.append("# Git diff patch unavailable: ").append(cause.getClass().getSimpleName()).append(System.lineSeparator());
        for (GitFileChange change : getChanges()) {
            builder.append(change.getType()).append(" ").append(change.getPath()).append(System.lineSeparator());
        }
        return builder.toString();
    }

    private boolean isRuntimePath(String path) {
        return path != null && (path.equals(".cx") || path.startsWith(".cx/"));
    }

    private final class ExcludeRuntimePathFilter extends TreeFilter {
        public boolean include(TreeWalk walker) throws MissingObjectException, IncorrectObjectTypeException, IOException {
            return !isRuntimePath(walker.getPathString());
        }

        public boolean shouldBeRecursive() {
            return true;
        }

        public TreeFilter clone() {
            return this;
        }
    }

    private Repository openRepository() {
        try {
            return new FileRepositoryBuilder()
                    .setWorkTree(workspace.toFile())
                    .findGitDir(workspace.toFile())
                    .build();
        } catch (IOException e) {
            File gitDir = workspace.resolve(".git").toFile();
            throw new IllegalStateException("打开 Git 仓库失败: " + gitDir, e);
        }
    }
}
