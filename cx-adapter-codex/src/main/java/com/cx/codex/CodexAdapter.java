package com.cx.codex;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class CodexAdapter {

    public AgentResult execute(AgentRequest request) {
        ProcessBuilder builder = new ProcessBuilder("codex", request.getPrompt());
        if (request.getWorkspace() != null) {
            builder.directory(request.getWorkspace().toFile());
        }
        builder.redirectErrorStream(true);
        try {
            Process process = builder.start();
            StringBuilder output = new StringBuilder();
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append(System.lineSeparator());
            }
            AgentResult result = new AgentResult();
            result.setExitCode(process.waitFor());
            result.setOutput(output.toString());
            return result;
        } catch (Exception e) {
            throw new IllegalStateException("调用 Codex CLI 失败", e);
        }
    }
}
