package com.cx.core.restore;

import com.cx.common.CxPaths;
import com.cx.common.FileSupport;
import com.cx.common.YamlSupport;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class FileRestoreTransactionRepository {
    private static final String MISSING_FILE_SHA256 = "<missing>";
    private static final String NON_REGULAR_FILE_SHA256 = "<non-regular-file>";

    private final Path workspace;

    public FileRestoreTransactionRepository(Path workspace) {
        this.workspace = workspace.toAbsolutePath().normalize();
    }

    public RestoreTransaction start(String taskId,
                                    String sourceCheckpointId,
                                    String preRestoreCheckpointId,
                                    List<String> updatedPaths) {
        RestoreTransaction transaction = new RestoreTransaction();
        transaction.setId(nextRestoreId(taskId));
        transaction.setTaskId(taskId);
        transaction.setSourceCheckpointId(sourceCheckpointId);
        transaction.setPreRestoreCheckpointId(preRestoreCheckpointId);
        transaction.setTimestamp(System.currentTimeMillis());

        Set<String> uniquePaths = new LinkedHashSet<String>(updatedPaths);
        int index = 1;
        for (String path : uniquePaths) {
            Path relativePath = safeRelativePath(path);
            Path originalFile = resolveWorkspaceFile(relativePath);
            RestoreFileSnapshot snapshot = new RestoreFileSnapshot();
            snapshot.setPath(relativePath.toString());
            snapshot.setExisted(Files.exists(originalFile));
            if (snapshot.isExisted()) {
                if (!Files.isRegularFile(originalFile)) {
                    throw new IllegalStateException("恢复前文件不是普通文件: " + relativePath);
                }
                String backupFile = "files/" + String.format("%03d.bin", index++);
                snapshot.setBackupFile(backupFile);
                try {
                    FileSupport.writeBytes(transactionDir(transaction).resolve(backupFile), FileSupport.readBytes(originalFile));
                } catch (IOException e) {
                    throw new IllegalStateException("保存恢复前文件失败: " + relativePath, e);
                }
            }
            transaction.getFiles().add(snapshot);
        }
        save(transaction);
        return transaction;
    }

    public void markApplied(RestoreTransaction transaction) {
        for (RestoreFileSnapshot snapshot : transaction.getFiles()) {
            snapshot.setRestoredSha256(sha256(resolveWorkspaceFile(safeRelativePath(snapshot.getPath()))));
        }
        transaction.setApplied(true);
        save(transaction);
    }

    public RestoreTransaction latestRollbackable(String taskId) {
        List<RestoreTransaction> transactions = list(taskId);
        Collections.reverse(transactions);
        for (RestoreTransaction transaction : transactions) {
            if (transaction.isApplied() && !transaction.isRolledBack()) {
                return transaction;
            }
        }
        return null;
    }

    public List<RestoreTransaction> listTransactions(String taskId) {
        return new ArrayList<RestoreTransaction>(list(taskId));
    }

    public RestoreTransaction find(String taskId, String restoreId) {
        if (restoreId == null || !restoreId.matches("RST-[0-9]{3,}")) {
            return null;
        }
        Path file = CxPaths.restoreDir(workspace, taskId, restoreId).resolve("transaction.yaml");
        if (!Files.exists(file)) {
            return null;
        }
        return YamlSupport.read(file, RestoreTransaction.class);
    }

    public List<String> changedSinceRestore(RestoreTransaction transaction) {
        List<String> changed = new ArrayList<String>();
        for (RestoreFileSnapshot snapshot : transaction.getFiles()) {
            String actual = sha256(resolveWorkspaceFile(safeRelativePath(snapshot.getPath())));
            if (!actual.equals(snapshot.getRestoredSha256())) {
                changed.add(snapshot.getPath());
            }
        }
        return changed;
    }

    public void rollback(RestoreTransaction transaction) {
        List<String> changed = changedSinceRestore(transaction);
        if (!changed.isEmpty()) {
            throw new IllegalStateException("回滚前文件状态已变化: " + changed);
        }
        for (RestoreFileSnapshot snapshot : transaction.getFiles()) {
            Path target = resolveWorkspaceFile(safeRelativePath(snapshot.getPath()));
            try {
                if (snapshot.isExisted()) {
                    FileSupport.writeBytes(target, FileSupport.readBytes(transactionDir(transaction).resolve(snapshot.getBackupFile())));
                } else {
                    Files.deleteIfExists(target);
                }
            } catch (IOException e) {
                throw new IllegalStateException("回滚文件失败: " + snapshot.getPath(), e);
            }
        }
        transaction.setRolledBack(true);
        save(transaction);
    }

    private void save(RestoreTransaction transaction) {
        YamlSupport.write(transactionFile(transaction), transaction);
    }

    private List<RestoreTransaction> list(String taskId) {
        Path restoresDir = CxPaths.restoresDir(workspace, taskId);
        if (!Files.exists(restoresDir)) {
            return Collections.emptyList();
        }
        List<RestoreTransaction> transactions = new ArrayList<RestoreTransaction>();
        try {
            for (Path restoreDir : Files.newDirectoryStream(restoresDir)) {
                Path transactionFile = restoreDir.resolve("transaction.yaml");
                if (Files.exists(transactionFile)) {
                    transactions.add(YamlSupport.read(transactionFile, RestoreTransaction.class));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取恢复事务失败: " + restoresDir, e);
        }
        Collections.sort(transactions, new Comparator<RestoreTransaction>() {
            public int compare(RestoreTransaction left, RestoreTransaction right) {
                return left.getId().compareTo(right.getId());
            }
        });
        return transactions;
    }

    private String nextRestoreId(String taskId) {
        return String.format("RST-%03d", list(taskId).size() + 1);
    }

    private Path transactionDir(RestoreTransaction transaction) {
        return CxPaths.restoreDir(workspace, transaction.getTaskId(), transaction.getId());
    }

    private Path transactionFile(RestoreTransaction transaction) {
        return transactionDir(transaction).resolve("transaction.yaml");
    }

    private Path safeRelativePath(String value) {
        if (value == null || value.trim().length() == 0) {
            throw new IllegalStateException("恢复文件路径为空");
        }
        Path relative = Paths.get(value).normalize();
        if (relative.isAbsolute() || relative.startsWith("..")) {
            throw new IllegalStateException("恢复文件路径非法: " + value);
        }
        return relative;
    }

    private Path resolveWorkspaceFile(Path relativePath) {
        Path resolved = workspace.resolve(relativePath).normalize();
        if (!resolved.startsWith(workspace)) {
            throw new IllegalStateException("恢复文件超出工作区: " + relativePath);
        }
        return resolved;
    }

    private String sha256(Path file) {
        if (!Files.exists(file)) {
            return MISSING_FILE_SHA256;
        }
        if (!Files.isRegularFile(file)) {
            return NON_REGULAR_FILE_SHA256;
        }
        try {
            byte[] bytes = FileSupport.readBytes(file);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            StringBuilder builder = new StringBuilder();
            for (byte value : hash) {
                builder.append(String.format("%02x", value & 0xff));
            }
            return builder.toString();
        } catch (IOException e) {
            throw new IllegalStateException("读取恢复文件失败: " + file, e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前 Java 运行时不支持 SHA-256", e);
        }
    }
}
