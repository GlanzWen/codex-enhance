package com.cx.core.context;

import com.cx.core.decision.Decision;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ContextBuildResult {
    private final List<ContextItem> selectedContextItems;
    private final List<Decision> selectedDecisions;
    private final List<String> selectedIds;
    private final int maxChars;
    private final int usedChars;
    private final int skippedCount;

    public ContextBuildResult(List<ContextItem> selectedContextItems,
                              List<Decision> selectedDecisions,
                              List<String> selectedIds,
                              int maxChars,
                              int usedChars,
                              int skippedCount) {
        this.selectedContextItems = Collections.unmodifiableList(new ArrayList<ContextItem>(selectedContextItems));
        this.selectedDecisions = Collections.unmodifiableList(new ArrayList<Decision>(selectedDecisions));
        this.selectedIds = Collections.unmodifiableList(new ArrayList<String>(selectedIds));
        this.maxChars = maxChars;
        this.usedChars = usedChars;
        this.skippedCount = skippedCount;
    }

    public static ContextBuildResult empty(int maxChars) {
        return new ContextBuildResult(Collections.<ContextItem>emptyList(), Collections.<Decision>emptyList(),
                Collections.<String>emptyList(), maxChars, 0, 0);
    }

    public List<ContextItem> getSelectedContextItems() {
        return selectedContextItems;
    }

    public List<Decision> getSelectedDecisions() {
        return selectedDecisions;
    }

    public List<String> getSelectedIds() {
        return selectedIds;
    }

    public int getMaxChars() {
        return maxChars;
    }

    public int getUsedChars() {
        return usedChars;
    }

    public int getSkippedCount() {
        return skippedCount;
    }

    public String toPromptSections() {
        StringBuilder builder = new StringBuilder();
        appendLine(builder, "## 已确认决策");
        if (selectedDecisions.isEmpty()) {
            appendLine(builder, "- 无");
        } else {
            for (Decision decision : selectedDecisions) {
                builder.append(formatDecisionBlock(decision));
            }
        }
        appendLine(builder, "");
        appendLine(builder, "## 任务补充上下文");
        if (selectedContextItems.isEmpty()) {
            appendLine(builder, "- 无");
        } else {
            for (ContextItem item : selectedContextItems) {
                builder.append(formatContextBlock(item));
            }
        }
        appendLine(builder, "");
        appendLine(builder, "## 补充上下文预算");
        appendLine(builder, "可用: " + maxChars + " 字符");
        appendLine(builder, "已使用: " + usedChars + " 字符");
        appendLine(builder, "已选: " + selectedIds.size());
        appendLine(builder, "未选: " + skippedCount);
        return builder.toString();
    }

    static String formatDecisionBlock(Decision decision) {
        StringBuilder builder = new StringBuilder();
        appendLine(builder, "- [" + nullToEmpty(decision.getId()) + "] " + nullToEmpty(decision.getTopic()));
        appendLine(builder, "  决定: " + nullToEmpty(decision.getDecision()));
        if (!decision.getReasons().isEmpty()) {
            appendLine(builder, "  原因:");
            for (String reason : decision.getReasons()) {
                appendLine(builder, "  - " + nullToEmpty(reason));
            }
        }
        if (!decision.getAlternatives().isEmpty()) {
            appendLine(builder, "  备选方案:");
            for (String alternative : decision.getAlternatives()) {
                appendLine(builder, "  - " + nullToEmpty(alternative));
            }
        }
        return builder.toString();
    }

    static String formatContextBlock(ContextItem item) {
        StringBuilder builder = new StringBuilder();
        appendLine(builder, "- [" + nullToEmpty(item.getId()) + "][P" + item.getPriority() + "]["
                + (item.getType() == null ? "" : item.getType().name()) + "]["
                + nullToEmpty(item.getSource()) + "]");
        appendLine(builder, "  " + nullToEmpty(item.getContent()));
        return builder.toString();
    }

    private static void appendLine(StringBuilder builder, String value) {
        builder.append(value).append(System.lineSeparator());
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
