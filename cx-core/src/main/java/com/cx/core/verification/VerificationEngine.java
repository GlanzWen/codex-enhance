package com.cx.core.verification;

import com.cx.core.task.Task;

import java.util.ArrayList;
import java.util.List;

public class VerificationEngine {
    private final FileVerificationRepository repository;

    public VerificationEngine(FileVerificationRepository repository) {
        this.repository = repository;
    }

    public VerificationReport verify(Task task, List<Verification> verifications) {
        VerificationReport report = new VerificationReport();
        report.setTaskId(task.getId());
        report.setTimestamp(System.currentTimeMillis());
        List<VerificationResult> results = new ArrayList<VerificationResult>();
        for (Verification verification : verifications) {
            long startedAt = System.currentTimeMillis();
            VerificationResult result;
            try {
                result = verification.verify(task);
            } catch (RuntimeException e) {
                result = new VerificationResult(verification.getName(), VerificationStatus.FAIL,
                        "验证执行失败: " + rootMessage(e));
                result.setFailureType(VerificationFailureType.EXECUTION);
            }
            result.setDurationMillis(System.currentTimeMillis() - startedAt);
            results.add(result);
        }
        report.setResults(results);
        return repository.save(report);
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }
}
