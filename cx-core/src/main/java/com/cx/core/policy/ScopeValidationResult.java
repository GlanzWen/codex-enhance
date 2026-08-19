package com.cx.core.policy;

import java.util.ArrayList;
import java.util.List;

public class ScopeValidationResult {
    private final List<String> allowedPaths = new ArrayList<String>();
    private final List<String> violations = new ArrayList<String>();

    public boolean isPassed() {
        return violations.isEmpty();
    }

    public List<String> getAllowedPaths() {
        return allowedPaths;
    }

    public List<String> getViolations() {
        return violations;
    }
}
