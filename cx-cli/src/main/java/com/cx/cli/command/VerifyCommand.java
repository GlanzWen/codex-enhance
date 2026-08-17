package com.cx.cli.command;

import com.cx.git.JGitService;
import picocli.CommandLine;

import java.nio.file.Files;
import java.nio.file.Path;

@CommandLine.Command(name = "verify", description = "执行 CX 基础验证")
public class VerifyCommand extends CommandSupport {

    public VerifyCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        boolean hasCx = Files.exists(workspace.resolve(".cx"));
        System.out.println("CX 目录: " + (hasCx ? "通过" : "失败"));
        if (Files.exists(workspace.resolve(".git"))) {
            JGitService gitService = new JGitService(workspace);
            System.out.println("Git 分支: " + gitService.currentBranch());
            System.out.println("Git 工作区干净: " + gitService.isClean());
        } else {
            System.out.println("Git: 未检测到");
        }
    }
}
