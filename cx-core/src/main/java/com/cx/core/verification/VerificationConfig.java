package com.cx.core.verification;

public class VerificationConfig {
    private VerificationCommandConfig compile = new VerificationCommandConfig();
    private VerificationCommandConfig test = new VerificationCommandConfig();

    public VerificationCommandConfig getCompile() {
        return compile;
    }

    public void setCompile(VerificationCommandConfig compile) {
        this.compile = compile == null ? new VerificationCommandConfig() : compile;
    }

    public VerificationCommandConfig getTest() {
        return test;
    }

    public void setTest(VerificationCommandConfig test) {
        this.test = test == null ? new VerificationCommandConfig() : test;
    }
}
