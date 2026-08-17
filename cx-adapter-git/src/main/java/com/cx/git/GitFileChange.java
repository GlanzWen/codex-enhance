package com.cx.git;

public class GitFileChange {
    private String path;
    private ChangeType type;

    public GitFileChange() {
    }

    public GitFileChange(String path, ChangeType type) {
        this.path = path;
        this.type = type;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public ChangeType getType() {
        return type;
    }

    public void setType(ChangeType type) {
        this.type = type;
    }
}
