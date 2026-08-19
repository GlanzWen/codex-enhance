package com.cx.core.event;

public class TaskEventLogCheckResult {
    private final boolean passed;
    private final int eventCount;
    private final int lineNumber;
    private final String message;

    private TaskEventLogCheckResult(boolean passed, int eventCount, int lineNumber, String message) {
        this.passed = passed;
        this.eventCount = eventCount;
        this.lineNumber = lineNumber;
        this.message = message;
    }

    public static TaskEventLogCheckResult passed(int eventCount) {
        return new TaskEventLogCheckResult(true, eventCount, 0, "");
    }

    public static TaskEventLogCheckResult failed(int eventCount, int lineNumber, String message) {
        return new TaskEventLogCheckResult(false, eventCount, lineNumber, message);
    }

    public boolean isPassed() {
        return passed;
    }

    public int getEventCount() {
        return eventCount;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public String getMessage() {
        return message;
    }
}
