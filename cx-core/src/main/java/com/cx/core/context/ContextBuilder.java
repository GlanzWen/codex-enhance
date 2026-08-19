package com.cx.core.context;

import com.cx.core.decision.Decision;
import com.cx.core.decision.DecisionStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class ContextBuilder {
    public static final int DEFAULT_MAX_CHARS = 12000;
    private static final int DECISION_PRIORITY = 4;

    public ContextBuildResult build(List<ContextItem> items, List<Decision> decisions, int maxChars) {
        if (maxChars < 1) {
            throw new IllegalArgumentException("上下文字符预算必须大于 0");
        }
        List<Candidate> candidates = new ArrayList<Candidate>();
        for (ContextItem item : safeContextItems(items)) {
            candidates.add(Candidate.forContext(item));
        }
        for (Decision decision : safeDecisions(decisions)) {
            if (decision.getStatus() == DecisionStatus.ACTIVE) {
                candidates.add(Candidate.forDecision(decision));
            }
        }
        Collections.sort(candidates, new Comparator<Candidate>() {
            public int compare(Candidate left, Candidate right) {
                int priority = Integer.compare(left.priority, right.priority);
                if (priority != 0) {
                    return priority;
                }
                int timestamp = Long.compare(left.timestamp, right.timestamp);
                if (timestamp != 0) {
                    return timestamp;
                }
                return left.id.compareTo(right.id);
            }
        });

        List<ContextItem> selectedItems = new ArrayList<ContextItem>();
        List<Decision> selectedDecisions = new ArrayList<Decision>();
        List<String> selectedIds = new ArrayList<String>();
        int usedChars = 0;
        for (int index = 0; index < candidates.size(); index++) {
            Candidate candidate = candidates.get(index);
            if (usedChars + candidate.block.length() > maxChars) {
                return new ContextBuildResult(selectedItems, selectedDecisions, selectedIds,
                        maxChars, usedChars, candidates.size() - index);
            }
            usedChars += candidate.block.length();
            selectedIds.add(candidate.id);
            if (candidate.contextItem != null) {
                selectedItems.add(candidate.contextItem);
            } else {
                selectedDecisions.add(candidate.decision);
            }
        }
        return new ContextBuildResult(selectedItems, selectedDecisions, selectedIds,
                maxChars, usedChars, 0);
    }

    private List<ContextItem> safeContextItems(List<ContextItem> items) {
        return items == null ? Collections.<ContextItem>emptyList() : items;
    }

    private List<Decision> safeDecisions(List<Decision> decisions) {
        return decisions == null ? Collections.<Decision>emptyList() : decisions;
    }

    private static class Candidate {
        private final String id;
        private final int priority;
        private final long timestamp;
        private final String block;
        private final ContextItem contextItem;
        private final Decision decision;

        private Candidate(String id, int priority, long timestamp, String block,
                          ContextItem contextItem, Decision decision) {
            this.id = id;
            this.priority = priority;
            this.timestamp = timestamp;
            this.block = block;
            this.contextItem = contextItem;
            this.decision = decision;
        }

        private static Candidate forContext(ContextItem item) {
            return new Candidate(item.getId(), item.getPriority(), item.getTimestamp(),
                    ContextBuildResult.formatContextBlock(item), item, null);
        }

        private static Candidate forDecision(Decision decision) {
            return new Candidate(decision.getId(), DECISION_PRIORITY, decision.getTimestamp(),
                    ContextBuildResult.formatDecisionBlock(decision), null, decision);
        }
    }
}
