package com.cx.git;

import java.util.List;

public interface GitService {
    String currentBranch();

    String currentCommit();

    List<GitFileChange> getChanges();

    String getDiff();

    boolean isClean();
}
