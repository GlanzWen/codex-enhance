package com.cx.core.restore;

public class RestoreFileSnapshot {
    private String path;
    private boolean existed;
    private String backupFile;
    private String restoredSha256;

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public boolean isExisted() {
        return existed;
    }

    public void setExisted(boolean existed) {
        this.existed = existed;
    }

    public String getBackupFile() {
        return backupFile;
    }

    public void setBackupFile(String backupFile) {
        this.backupFile = backupFile;
    }

    public String getRestoredSha256() {
        return restoredSha256;
    }

    public void setRestoredSha256(String restoredSha256) {
        this.restoredSha256 = restoredSha256;
    }
}
