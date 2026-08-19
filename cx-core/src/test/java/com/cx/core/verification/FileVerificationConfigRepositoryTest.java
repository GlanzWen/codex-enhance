package com.cx.core.verification;

import com.cx.common.FileSupport;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class FileVerificationConfigRepositoryTest {

    @Test
    public void loadsVerificationSectionFromCompleteCxConfig() throws Exception {
        Path workspace = Files.createTempDirectory("cx-verification-config-full-test");
        FileSupport.writeString(workspace.resolve(".cx/config.yaml"), "version: 1\n"
                + "task:\n"
                + "  autoCheckpoint: true\n"
                + "git:\n"
                + "  enabled: true\n"
                + "verification:\n"
                + "  compile:\n"
                + "    enabled: true\n"
                + "    command: [java, -version]\n"
                + "  test:\n"
                + "    enabled: false\n"
                + "    command: []\n");

        VerificationConfig config = new FileVerificationConfigRepository(workspace).load();

        assertTrue(config.getCompile().isEnabled());
        assertTrue(config.getCompile().getCommand().contains("java"));
        assertFalse(config.getTest().isEnabled());
    }

    @Test
    public void acceptsLegacyBooleanVerificationSwitches() throws Exception {
        Path workspace = Files.createTempDirectory("cx-verification-config-legacy-test");
        FileSupport.writeString(workspace.resolve(".cx/config.yaml"), "version: 1\n"
                + "verification:\n"
                + "  compile: true\n"
                + "  test: false\n");

        VerificationConfig config = new FileVerificationConfigRepository(workspace).load();

        assertTrue(config.getCompile().isEnabled());
        assertFalse(config.getTest().isEnabled());
        assertTrue(config.getCompile().getCommand().isEmpty());
    }

    @Test
    public void loadsCommandTimeoutSecondsFromStructuredVerificationConfig() throws Exception {
        Path workspace = Files.createTempDirectory("cx-verification-config-timeout-test");
        FileSupport.writeString(workspace.resolve(".cx/config.yaml"), "version: 1\n"
                + "verification:\n"
                + "  compile:\n"
                + "    enabled: true\n"
                + "    timeoutSeconds: 12\n"
                + "    command: [java, -version]\n"
                + "  test:\n"
                + "    enabled: false\n"
                + "    command: []\n");

        VerificationConfig config = new FileVerificationConfigRepository(workspace).load();

        assertEquals(12L, config.getCompile().getTimeoutSeconds());
        assertEquals(300L, config.getTest().getTimeoutSeconds());
    }
}
