package com.cx.codex;

import java.nio.file.Path;

public class AgentRequest {
    private Path workspace;
    private String prompt;

    public Path getWorkspace() {
        return workspace;
    }

    public void setWorkspace(Path workspace) {
        this.workspace = workspace;
    }

    public String getPrompt() {
        return prompt;
    }

    public void setPrompt(String prompt) {
        this.prompt = prompt;
    }
}
