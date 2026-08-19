package com.cx.core.verification;

import java.util.ArrayList;
import java.util.List;

public class VerificationCommandConfig {
    public static final long DEFAULT_TIMEOUT_SECONDS = 300L;

    private boolean enabled;
    private List<String> command = new ArrayList<String>();
    private long timeoutSeconds = DEFAULT_TIMEOUT_SECONDS;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<String> getCommand() {
        return command;
    }

    public void setCommand(List<String> command) {
        this.command = command == null ? new ArrayList<String>() : command;
    }

    public long getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(long timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }
}
