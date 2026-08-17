package com.cx.cli.command;

import com.cx.git.GitFileChange;
import com.cx.git.JGitService;
import picocli.CommandLine;

import java.nio.file.Path;
import java.util.List;

@CommandLine.Command(name = "diff", description = "查看 Git 修改")
public class DiffCommand extends CommandSupport {

    public DiffCommand(Path workspace) {
        super(workspace);
    }

    public void run() {
        JGitService gitService = new JGitService(workspace);
        List<GitFileChange> changes = gitService.getChanges();
        if (changes.isEmpty()) {
            System.out.println("Git 工作区干净。");
            return;
        }
        System.out.println("修改文件:");
        for (GitFileChange change : changes) {
            System.out.println(change.getType() + " " + change.getPath());
        }
    }
}
