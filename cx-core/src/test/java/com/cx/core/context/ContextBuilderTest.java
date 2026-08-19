package com.cx.core.context;

import com.cx.core.decision.Decision;
import com.cx.core.decision.DecisionStatus;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ContextBuilderTest {

    @Test
    public void selectsCandidatesByPriorityTimestampAndId() {
        ContextItem critical = context("CTX-001", ContextType.CONSTRAINT, 1, 100L, "关键约束");
        ContextItem history = context("CTX-002", ContextType.HISTORY, 7, 300L, "历史线索");
        Decision decision = decision("DEC-001", 200L, "使用稳定方案");

        ContextBuildResult result = new ContextBuilder().build(
                Arrays.asList(history, critical), Arrays.asList(decision), 10000);

        assertEquals(Arrays.asList("CTX-001", "DEC-001", "CTX-002"), result.getSelectedIds());
        assertEquals(2, result.getSelectedContextItems().size());
        assertEquals(1, result.getSelectedDecisions().size());
        assertEquals(0, result.getSkippedCount());
    }

    @Test
    public void stopsAtFirstBlockThatExceedsBudgetWithoutTruncatingLaterItems() {
        ContextItem critical = context("CTX-001", ContextType.CONSTRAINT, 1, 100L, "关键约束");
        ContextItem history = context("CTX-002", ContextType.HISTORY, 7, 300L, "历史线索");
        Decision decision = decision("DEC-001", 200L, "决策内容");
        ContextBuilder builder = new ContextBuilder();
        int criticalBlockLength = builder.build(Arrays.asList(critical),
                Collections.<Decision>emptyList(), 10000).getUsedChars();

        ContextBuildResult limited = builder.build(Arrays.asList(critical, history),
                Arrays.asList(decision), criticalBlockLength);

        assertEquals(Arrays.asList("CTX-001"), limited.getSelectedIds());
        assertEquals(1, limited.getSelectedContextItems().size());
        assertEquals(0, limited.getSelectedDecisions().size());
        assertEquals(2, limited.getSkippedCount());
        assertTrue(limited.toPromptSections().contains("关键约束"));
        assertFalse(limited.toPromptSections().contains("决策内容"));
        assertFalse(limited.toPromptSections().contains("历史线索"));
    }

    @Test
    public void rendersEmptySectionsAndRejectsNonPositiveBudget() {
        ContextBuilder builder = new ContextBuilder();
        ContextBuildResult empty = builder.build(Collections.<ContextItem>emptyList(),
                Collections.<Decision>emptyList(), 10);

        assertEquals(0, empty.getUsedChars());
        assertEquals(0, empty.getSkippedCount());
        assertTrue(empty.toPromptSections().contains("## 已确认决策"));
        assertTrue(empty.toPromptSections().contains("## 任务补充上下文"));
        assertTrue(empty.toPromptSections().contains("- 无"));

        try {
            builder.build(Collections.<ContextItem>emptyList(), Collections.<Decision>emptyList(), 0);
        } catch (IllegalArgumentException e) {
            assertEquals("上下文字符预算必须大于 0", e.getMessage());
            return;
        }
        throw new AssertionError("预算为 0 时必须拒绝构建");
    }

    private ContextItem context(String id, ContextType type, int priority, long timestamp, String content) {
        ContextItem item = new ContextItem();
        item.setId(id);
        item.setType(type);
        item.setPriority(priority);
        item.setSource("manual");
        item.setContent(content);
        item.setTimestamp(timestamp);
        return item;
    }

    private Decision decision(String id, long timestamp, String content) {
        Decision decision = new Decision();
        decision.setId(id);
        decision.setTopic("技术方案");
        decision.setDecision(content);
        decision.setStatus(DecisionStatus.ACTIVE);
        decision.setTimestamp(timestamp);
        return decision;
    }
}
