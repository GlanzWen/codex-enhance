package com.cx.core.verification;

import com.cx.core.task.Task;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class CommandVerification implements Verification {
    private static final long MIN_TIMEOUT_SECONDS = 1L;
    private static final long MAX_TIMEOUT_SECONDS = 3600L;
    private static final int DIAGNOSTIC_TAIL_MAX_BYTES = 4096;

    private final String name;
    private final VerificationCommandConfig config;
    private final Path workspace;
    private String diagnosticTail = "";

    public CommandVerification(String name, VerificationCommandConfig config, Path workspace) {
        this.name = name;
        this.config = config;
        this.workspace = workspace;
    }

    public String getName() {
        return name;
    }

    public String getDiagnosticTail() {
        return diagnosticTail;
    }

    public VerificationResult verify(Task task) {
        diagnosticTail = "";
        if (!config.isEnabled()) {
            return new VerificationResult(name, VerificationStatus.SKIP, "未启用");
        }
        List<String> command = new ArrayList<String>(config.getCommand());
        if (command.isEmpty() || isBlank(command.get(0))) {
            return failed("已启用但未配置命令", VerificationFailureType.INVALID_CONFIGURATION,
                    null, Long.valueOf(config.getTimeoutSeconds()));
        }
        long timeoutSeconds = config.getTimeoutSeconds();
        if (timeoutSeconds < MIN_TIMEOUT_SECONDS || timeoutSeconds > MAX_TIMEOUT_SECONDS) {
            return failed("超时时间必须在 " + MIN_TIMEOUT_SECONDS + " 到 " + MAX_TIMEOUT_SECONDS + " 秒之间",
                    VerificationFailureType.INVALID_CONFIGURATION, null, Long.valueOf(timeoutSeconds));
        }
        Path output = null;
        try {
            output = Files.createTempFile("cx-verification-", ".log");
            Process process = new ProcessBuilder(command)
                    .directory(workspace.toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.to(output.toFile()))
                    .start();
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor(5L, TimeUnit.SECONDS);
                diagnosticTail = diagnosticTail(output);
                return failed("命令执行超时: " + timeoutSeconds + " 秒", VerificationFailureType.TIMEOUT,
                        null, Long.valueOf(timeoutSeconds));
            }
            int exitCode = process.exitValue();
            if (exitCode == 0) {
                VerificationResult result = new VerificationResult(name, VerificationStatus.PASS, "命令执行通过");
                result.setExitCode(Integer.valueOf(exitCode));
                result.setTimeoutSeconds(Long.valueOf(timeoutSeconds));
                return result;
            }
            diagnosticTail = diagnosticTail(output);
            return failed("命令退出码: " + exitCode, VerificationFailureType.COMMAND_EXIT,
                    Integer.valueOf(exitCode), Long.valueOf(timeoutSeconds));
        } catch (IOException e) {
            return failed("命令启动失败: " + rootMessage(e), VerificationFailureType.STARTUP,
                    null, Long.valueOf(timeoutSeconds));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failed("命令执行被中断", VerificationFailureType.INTERRUPTED,
                    null, Long.valueOf(timeoutSeconds));
        } finally {
            if (output != null) {
                try {
                    Files.deleteIfExists(output);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private VerificationResult failed(String message, VerificationFailureType failureType,
                                      Integer exitCode, Long timeoutSeconds) {
        VerificationResult result = new VerificationResult(name, VerificationStatus.FAIL, message);
        result.setFailureType(failureType);
        result.setExitCode(exitCode);
        result.setTimeoutSeconds(timeoutSeconds);
        return result;
    }

    private String diagnosticTail(Path output) {
        try {
            long size = Files.size(output);
            long start = Math.max(0L, size - DIAGNOSTIC_TAIL_MAX_BYTES);
            int length = (int) (size - start);
            ByteBuffer buffer = ByteBuffer.allocate(length);
            SeekableByteChannel channel = Files.newByteChannel(output);
            try {
                channel.position(start);
                while (buffer.hasRemaining() && channel.read(buffer) != -1) {
                }
            } finally {
                channel.close();
            }
            return redact(new String(buffer.array(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return "";
        }
    }

    private String redact(String diagnostic) {
        String value = diagnostic.replaceAll("(?i)(token|password|passwd|secret|api[_-]?key|authorization)(\\s*[=:]\\s*)([^\\s]+)", "$1$2***");
        return value.replaceAll("(?i)(bearer\\s+)([^\\s]+)", "$1***");
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().length() == 0;
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }
}
