package com.cx.core.verification;

public class VerificationResult {
    private String name;
    private VerificationStatus status;
    private String message;
    private long durationMillis;
    private Integer exitCode;
    private Long timeoutSeconds;
    private VerificationFailureType failureType;

    public VerificationResult() {
    }

    public VerificationResult(String name, VerificationStatus status, String message) {
        this.name = name;
        this.status = status;
        this.message = message;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public void setStatus(VerificationStatus status) {
        this.status = status;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public long getDurationMillis() {
        return durationMillis;
    }

    public void setDurationMillis(long durationMillis) {
        this.durationMillis = durationMillis;
    }

    public Integer getExitCode() {
        return exitCode;
    }

    public void setExitCode(Integer exitCode) {
        this.exitCode = exitCode;
    }

    public Long getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(Long timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }

    public VerificationFailureType getFailureType() {
        return failureType;
    }

    public void setFailureType(VerificationFailureType failureType) {
        this.failureType = failureType;
    }
}
