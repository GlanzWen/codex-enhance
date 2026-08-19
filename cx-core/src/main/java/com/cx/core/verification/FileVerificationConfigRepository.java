package com.cx.core.verification;

import com.cx.common.CxPaths;
import com.cx.common.FileSupport;
import org.yaml.snakeyaml.Yaml;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class FileVerificationConfigRepository {
    private final Path workspace;

    public FileVerificationConfigRepository(Path workspace) {
        this.workspace = workspace;
    }

    public VerificationConfig load() {
        Path file = CxPaths.cxDir(workspace).resolve("config.yaml");
        if (!Files.exists(file)) {
            return new VerificationConfig();
        }
        Object root = new Yaml().load(FileSupport.readString(file));
        if (!(root instanceof Map)) {
            return new VerificationConfig();
        }
        Object verification = ((Map<?, ?>) root).get("verification");
        if (!(verification instanceof Map)) {
            return new VerificationConfig();
        }
        Map<?, ?> values = (Map<?, ?>) verification;
        VerificationConfig config = new VerificationConfig();
        config.setCompile(commandConfig(values.get("compile")));
        config.setTest(commandConfig(values.get("test")));
        return config;
    }

    private VerificationCommandConfig commandConfig(Object value) {
        VerificationCommandConfig config = new VerificationCommandConfig();
        if (value instanceof Boolean) {
            config.setEnabled(((Boolean) value).booleanValue());
            return config;
        }
        if (!(value instanceof Map)) {
            return config;
        }
        Map<?, ?> values = (Map<?, ?>) value;
        Object enabled = values.get("enabled");
        if (enabled instanceof Boolean) {
            config.setEnabled(((Boolean) enabled).booleanValue());
        } else if (enabled instanceof String) {
            config.setEnabled(Boolean.parseBoolean((String) enabled));
        }
        config.setCommand(command(values.get("command")));
        config.setTimeoutSeconds(timeoutSeconds(values.get("timeoutSeconds")));
        return config;
    }

    private long timeoutSeconds(Object value) {
        if (value == null) {
            return VerificationCommandConfig.DEFAULT_TIMEOUT_SECONDS;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value instanceof String) {
            try {
                return Long.parseLong((String) value);
            } catch (NumberFormatException e) {
                return 0L;
            }
        }
        return 0L;
    }

    private List<String> command(Object value) {
        if (!(value instanceof List)) {
            return Collections.emptyList();
        }
        List<String> command = new ArrayList<String>();
        for (Object argument : (List<?>) value) {
            if (argument instanceof String) {
                command.add((String) argument);
            }
        }
        return command;
    }
}
