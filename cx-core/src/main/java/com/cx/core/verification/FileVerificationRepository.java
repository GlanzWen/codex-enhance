package com.cx.core.verification;

import com.cx.common.CxPaths;
import com.cx.common.FileSupport;
import com.cx.common.YamlSupport;
import com.cx.core.task.Task;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class FileVerificationRepository {
    private final Path workspace;

    public FileVerificationRepository(Path workspace) {
        this.workspace = workspace;
    }

    public VerificationReport save(VerificationReport report) {
        if (report.getId() == null || report.getId().trim().length() == 0) {
            report.setId(nextId(report.getTaskId()));
        }
        Path file = CxPaths.verificationFile(workspace, report.getTaskId(), report.getId());
        FileSupport.ensureDirectory(file.getParent());
        YamlSupport.write(file, report);
        return report;
    }

    public VerificationReport latest(String taskId) {
        List<VerificationReport> reports = list(taskId);
        return reports.isEmpty() ? null : reports.get(reports.size() - 1);
    }

    private String nextId(String taskId) {
        return String.format("VRF-%03d", list(taskId).size() + 1);
    }

    private List<VerificationReport> list(String taskId) {
        Path directory = CxPaths.verificationsDir(workspace, taskId);
        if (!Files.exists(directory)) {
            return Collections.emptyList();
        }
        List<VerificationReport> reports = new ArrayList<VerificationReport>();
        try {
            for (Path reportFile : Files.newDirectoryStream(directory)) {
                if (Files.isRegularFile(reportFile) && reportFile.getFileName().toString().endsWith(".yaml")) {
                    reports.add(YamlSupport.read(reportFile, VerificationReport.class));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取验证报告失败: " + directory, e);
        }
        Collections.sort(reports, new Comparator<VerificationReport>() {
            public int compare(VerificationReport left, VerificationReport right) {
                return left.getId().compareTo(right.getId());
            }
        });
        return reports;
    }
}
