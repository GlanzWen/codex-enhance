package com.cx.core.verification;

import com.cx.core.task.Task;

public interface Verification {
    String getName();

    VerificationResult verify(Task task);
}
