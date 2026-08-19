package com.cx.core.verification;

import com.cx.core.policy.ScopeValidationResult;
import com.cx.core.policy.ScopeValidator;
import com.cx.core.task.Task;

import java.util.ArrayList;
import java.util.List;

public class ScopeVerification implements Verification {
    private final ScopeValidator validator;
    private final List<String> paths;

    public ScopeVerification(ScopeValidator validator, List<String> paths) {
        this.validator = validator;
        this.paths = new ArrayList<String>(paths);
    }

    public String getName() {
        return "范围";
    }

    public VerificationResult verify(Task task) {
        ScopeValidationResult validation = validator.validate(task.getScope(), paths);
        if (validation.isPassed()) {
            return new VerificationResult(getName(), VerificationStatus.PASS,
                    "所有修改文件均在任务范围内");
        }
        return new VerificationResult(getName(), VerificationStatus.FAIL,
                "超出任务范围: " + join(validation.getViolations()));
    }

    private String join(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                builder.append(", ");
            }
            builder.append(values.get(index));
        }
        return builder.toString();
    }
}
