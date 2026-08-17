package com.cx.core.resume;

import com.cx.core.checkpoint.Checkpoint;

import java.util.ArrayList;
import java.util.List;

public class ResumeState {
    private final List<String> mismatches;

    private ResumeState(List<String> mismatches) {
        this.mismatches = mismatches;
    }

    public static ResumeState compare(Checkpoint checkpoint,
                                      String currentBranch,
                                      String currentCommit,
                                      String currentDirtyState) {
        List<String> mismatches = new ArrayList<String>();
        compareValue(mismatches, "分支不一致", checkpoint.getGitBranch(), currentBranch);
        compareValue(mismatches, "提交不一致", checkpoint.getGitCommit(), currentCommit);
        compareValue(mismatches, "工作区状态不一致", checkpoint.getGitDirtyState(), currentDirtyState);
        return new ResumeState(mismatches);
    }

    public boolean hasMismatch() {
        return !mismatches.isEmpty();
    }

    public String describe() {
        if (mismatches.isEmpty()) {
            return "Git 状态一致";
        }
        StringBuilder builder = new StringBuilder("Git 状态不一致:");
        for (String mismatch : mismatches) {
            builder.append(System.lineSeparator()).append("- ").append(mismatch);
        }
        return builder.toString();
    }

    private static void compareValue(List<String> mismatches, String label, String expected, String actual) {
        String normalizedExpected = expected == null ? "" : expected;
        String normalizedActual = actual == null ? "" : actual;
        if (!normalizedExpected.equals(normalizedActual)) {
            mismatches.add(label + ": checkpoint=[" + normalizedExpected + "], current=[" + normalizedActual + "]");
        }
    }
}
