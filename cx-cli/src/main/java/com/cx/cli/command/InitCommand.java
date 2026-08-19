package com.cx.cli.command;

import com.cx.common.CxPaths;
import com.cx.common.FileSupport;
import picocli.CommandLine;

import java.nio.file.Files;
import java.nio.file.Path;

@CommandLine.Command(name = "init", description = "初始化 CX 工作目录")
public class InitCommand extends CommandSupport {

    public InitCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        FileSupport.ensureDirectory(CxPaths.tasksDir(workspace));
        FileSupport.ensureDirectory(CxPaths.cxDir(workspace).resolve("memory"));
        FileSupport.writeString(CxPaths.cxDir(workspace).resolve("config.yaml"), defaultConfig());
        System.out.println("CX 项目已初始化: " + CxPaths.cxDir(workspace));
        System.out.println(Files.exists(workspace.resolve(".git")) ? "Git: 已检测到" : "Git: 未检测到");
    }

    private String defaultConfig() {
        return "version: 1\n"
                + "task:\n"
                + "  autoCheckpoint: true\n"
                + "git:\n"
                + "  enabled: true\n"
                + "verification:\n"
                + "  compile:\n"
                + "    enabled: false\n"
                + "    timeoutSeconds: 300\n"
                + "    command: []\n"
                + "  test:\n"
                + "    enabled: false\n"
                + "    timeoutSeconds: 300\n"
                + "    command: []\n";
    }
}
