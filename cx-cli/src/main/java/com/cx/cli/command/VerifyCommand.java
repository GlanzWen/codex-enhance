package com.cx.cli.command;

import com.cx.core.policy.ScopeValidator;
import com.cx.core.event.TaskEventType;
import com.cx.core.task.Task;
import com.cx.core.verification.FileVerificationRepository;
import com.cx.core.verification.FileVerificationConfigRepository;
import com.cx.core.verification.CommandVerification;
import com.cx.core.verification.VerificationCommandConfig;
import com.cx.core.verification.VerificationConfig;
import com.cx.core.verification.ScopeVerification;
import com.cx.core.verification.Verification;
import com.cx.core.verification.VerificationEngine;
import com.cx.core.verification.VerificationReport;
import com.cx.core.verification.VerificationResult;
import com.cx.core.verification.VerificationStatus;
import com.cx.git.GitFileChange;
import com.cx.git.JGitService;
import picocli.CommandLine;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@CommandLine.Command(name = "verify", description = "执行 CX 基础验证")
public class VerifyCommand extends CommandSupport {
    @CommandLine.Option(names = "--verbose", description = "在当前终端输出受限的失败诊断尾部")
    private boolean verbose;

    public VerifyCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        Task task = taskService().current();
        if (task == null) {
            throw new CommandLine.ParameterException(new CommandLine(this), "当前没有任务，无法 verify。");
        }

        final JGitService gitService = new JGitService(workspace);
        ConfiguredCommandVerification compileVerification = configuredCommandVerification("编译", true);
        ConfiguredCommandVerification testVerification = configuredCommandVerification("测试", false);
        List<Verification> verifications = Arrays.<Verification>asList(
                environmentVerification(),
                gitVerification(gitService),
                scopeVerification(gitService),
                compileVerification,
                testVerification);
        VerificationReport report = new VerificationEngine(new FileVerificationRepository(workspace))
                .verify(task, verifications);
        recordEvent(task, TaskEventType.VERIFICATION_COMPLETED,
                report.isPassed() ? "验证通过" : "验证失败", report.getId());
        printReport(report, compileVerification, testVerification);
        if (!report.isPassed()) {
            throw new CommandLine.ParameterException(new CommandLine(this),
                    "验证失败，报告已保存: " + report.getId());
        }
    }

    private Verification environmentVerification() {
        return new Verification() {
            public String getName() {
                return "环境";
            }

            public VerificationResult verify(Task task) {
                if (Files.isDirectory(workspace.resolve(".cx"))) {
                    return new VerificationResult(getName(), VerificationStatus.PASS, "CX 目录已检测到");
                }
                return new VerificationResult(getName(), VerificationStatus.FAIL, "未检测到 .cx 目录");
            }
        };
    }

    private Verification gitVerification(final JGitService gitService) {
        return new Verification() {
            public String getName() {
                return "Git";
            }

            public VerificationResult verify(Task task) {
                if (!Files.exists(workspace.resolve(".git"))) {
                    return new VerificationResult(getName(), VerificationStatus.FAIL, "未检测到 Git 仓库");
                }
                return new VerificationResult(getName(), VerificationStatus.PASS,
                        "已检测到 " + gitService.currentBranch());
            }
        };
    }

    private Verification scopeVerification(final JGitService gitService) {
        return new Verification() {
            public String getName() {
                return "范围";
            }

            public VerificationResult verify(Task task) {
                List<String> paths = new ArrayList<String>();
                for (GitFileChange change : gitService.getChanges()) {
                    paths.add(change.getPath());
                }
                return new ScopeVerification(new ScopeValidator(), paths).verify(task);
            }
        };
    }

    private ConfiguredCommandVerification configuredCommandVerification(String name, boolean compile) {
        return new ConfiguredCommandVerification(name, compile);
    }

    private void printReport(VerificationReport report, ConfiguredCommandVerification compileVerification,
                             ConfiguredCommandVerification testVerification) {
        System.out.println("验证报告: " + report.getId());
        for (VerificationResult result : report.getResults()) {
            System.out.println("- " + result.getStatus() + " " + result.getName() + ": " + result.getMessage());
        }
        if (verbose) {
            printDiagnostic("编译", compileVerification.getDiagnosticTail());
            printDiagnostic("测试", testVerification.getDiagnosticTail());
        }
        System.out.println("总体: " + (report.isPassed() ? "PASS" : "FAIL"));
    }

    private void printDiagnostic(String name, String diagnosticTail) {
        if (diagnosticTail == null || diagnosticTail.trim().length() == 0) {
            return;
        }
        System.out.println("诊断输出（" + name + "）:");
        System.out.println(diagnosticTail);
    }

    private final class ConfiguredCommandVerification implements Verification {
        private final String name;
        private final boolean compile;
        private CommandVerification commandVerification;

        private ConfiguredCommandVerification(String name, boolean compile) {
            this.name = name;
            this.compile = compile;
        }

        public String getName() {
            return name;
        }

        public VerificationResult verify(Task task) {
            VerificationConfig config = new FileVerificationConfigRepository(workspace).load();
            VerificationCommandConfig command = compile ? config.getCompile() : config.getTest();
            commandVerification = new CommandVerification(name, command, workspace);
            return commandVerification.verify(task);
        }

        private String getDiagnosticTail() {
            return commandVerification == null ? "" : commandVerification.getDiagnosticTail();
        }
    }
}
